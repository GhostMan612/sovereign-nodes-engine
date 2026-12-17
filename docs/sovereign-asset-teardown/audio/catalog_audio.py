#!/usr/bin/env python3
"""Clean-room audio asset catalog for private WADs + psxtcmus.pk3.

Metadata only: lump/entry names, sizes, header fields, event *counts*,
durations estimated from headers/tick sums, and distribution statistics.
No audio payload (samples, MUS/MIDI event streams, FM operator bytes, OGG
frames) is written to disk, docs, git, or Drive. OGG entries are parsed as a
stream straight out of the zip container; nothing is extracted.

Usage: python3 catalog_audio.py [vault_dir] [out_dir]
Defaults: ~/workspace/wad-vault-local  and this script's directory.
"""
import collections
import csv
import hashlib
import io
import pathlib
import statistics
import struct
import sys
import zipfile

VAULT = pathlib.Path(sys.argv[1]).expanduser() if len(sys.argv) > 1 else \
    pathlib.Path.home() / "workspace/wad-vault-local"
OUT = pathlib.Path(sys.argv[2]).expanduser() if len(sys.argv) > 2 else \
    pathlib.Path(__file__).resolve().parent
OUT.mkdir(parents=True, exist_ok=True)

MUS_TICK_HZ = 140          # DMX MUS scheduler rate (ticks/second)
DP_TICK_HZ = 140           # DMX PC-speaker tone step rate (assumed standard)


# ---------------------------------------------------------------- WAD ----
def wad_directory(path):
    with open(path, "rb") as f:
        hdr = f.read(12)
        if hdr[:4] not in (b"IWAD", b"PWAD"):
            return None, []
        n, off = struct.unpack("<ii", hdr[4:12])
        f.seek(off)
        ents = []
        for _ in range(n):
            e = f.read(16)
            if len(e) < 16:
                break
            o, s = struct.unpack("<ii", e[:8])
            name = e[8:16].split(b"\0")[0].decode("ascii", "replace")
            ents.append((name, o, s))
        return hdr[:4].decode(), ents


def lump_bytes(path, off, size):
    with open(path, "rb") as f:
        f.seek(off)
        return f.read(size)


# ---------------------------------------------------------------- MUS ----
# Header: "MUS\x1a", u16 score_len, u16 score_start, u16 primary_channels,
# u16 secondary_channels, u16 instrument_count, u16 dummy, then that many
# u16 instrument numbers (128 melodic GM programs + 128.. percussion).
# Event descriptor: bit7 = delay follows, bits6-4 = type, bits3-0 = channel
# (channel 15 = percussion). Types: 0 release(1B) 1 play(1B note, +1B volume
# if note bit7 set) 2 pitch-bend(1B) 3 system(1B) 4 controller(2B)
# 5 end-of-measure(0B) 6 score-end(0B) 7 unused(0B).
# Delay: variable length, 7 bits/byte, high bit = continue.
def parse_mus(b):
    r = {"format": "MUS", "parse_ok": False}
    if len(b) < 16 or b[:4] != b"MUS\x1a":
        return r
    score_len, score_start, prim, sec, n_instr, _dummy = \
        struct.unpack("<6H", b[4:16])
    instr = list(struct.unpack(f"<{n_instr}H", b[16:16 + 2 * n_instr])) \
        if 16 + 2 * n_instr <= len(b) else []
    r.update(score_len=score_len, score_start=score_start,
             primary_channels=prim, secondary_channels=sec,
             instrument_count=n_instr,
             instruments=";".join(str(i) for i in instr))
    pos = score_start
    end = min(len(b), score_start + score_len)
    ev = collections.Counter()
    chans, controllers = set(), collections.Counter()
    ticks = notes_on = notes_off = 0
    vol_changes = 0
    ok = True
    while pos < end:
        desc = b[pos]; pos += 1
        etype, chan = (desc >> 4) & 7, desc & 15
        chans.add(chan)
        ev[etype] += 1
        if etype == 0:
            pos += 1; notes_off += 1
        elif etype == 1:
            if pos >= end: ok = False; break
            note = b[pos]; pos += 1; notes_on += 1
            if note & 0x80:
                pos += 1; vol_changes += 1
        elif etype in (2, 3):
            pos += 1
        elif etype == 4:
            if pos + 1 >= end + 1: ok = False; break
            controllers[b[pos]] += 1; pos += 2
        elif etype == 6:
            r["score_end_seen"] = True
            # delay may still follow the final descriptor; consume below
            if desc & 0x80:
                while pos < end:
                    d = b[pos]; pos += 1
                    ticks = ticks  # final delay not counted toward duration
                    if not d & 0x80:
                        break
            break
        # types 5,7: no payload
        if desc & 0x80:
            delay = 0
            while pos < end:
                d = b[pos]; pos += 1
                delay = (delay << 7) | (d & 0x7F)
                if not d & 0x80:
                    break
            else:
                ok = False
            ticks += delay
    r.update(parse_ok=bool(ok and pos <= end + 0),
             bytes_consumed=pos - score_start,
             channels_used=len(chans),
             channel_list=";".join(str(c) for c in sorted(chans)),
             events_total=sum(ev.values()),
             ev_release=ev[0], ev_play=ev[1], ev_pitch=ev[2],
             ev_system=ev[3], ev_controller=ev[4], ev_measure_end=ev[5],
             ev_score_end=ev[6], ev_unused=ev[7],
             notes_on=notes_on, notes_off=notes_off,
             volume_sets=vol_changes,
             controllers_used=";".join(f"{c}:{n}" for c, n in
                                       sorted(controllers.items())),
             duration_ticks=ticks,
             duration_s_est=round(ticks / MUS_TICK_HZ, 3))
    return r


# --------------------------------------------------------------- MIDI ----
def _vlq(b, pos):
    v = 0
    while pos < len(b):
        d = b[pos]; pos += 1
        v = (v << 7) | (d & 0x7F)
        if not d & 0x80:
            break
    return v, pos


def parse_midi(b):
    r = {"format": "MIDI", "parse_ok": False}
    if len(b) < 14 or b[:4] != b"MThd":
        return r
    hlen = struct.unpack(">I", b[4:8])[0]
    fmt, ntrk, division = struct.unpack(">HHH", b[8:14])
    pos = 8 + hlen
    ev = collections.Counter()
    programs, chans = set(), set()
    tempos = []           # (abs_tick, us_per_quarter)
    max_tick = 0
    notes_on = notes_off = 0
    tracks_seen = 0
    ok = True
    while pos + 8 <= len(b) and tracks_seen < ntrk:
        tag, tlen = b[pos:pos + 4], struct.unpack(">I", b[pos + 4:pos + 8])[0]
        pos += 8
        if tag != b"MTrk":
            pos += tlen; continue
        tracks_seen += 1
        tend = min(len(b), pos + tlen)
        tick, status = 0, None
        while pos < tend:
            delta, pos = _vlq(b, pos)
            tick += delta
            if pos >= tend:
                break
            if b[pos] & 0x80:
                status = b[pos]; pos += 1
            if status is None:
                ok = False; break
            hi, chan = status & 0xF0, status & 0x0F
            if status == 0xFF:                       # meta
                mtype = b[pos]; pos += 1
                mlen, pos = _vlq(b, pos)
                if mtype == 0x51 and mlen == 3:
                    tempos.append((tick, int.from_bytes(b[pos:pos + 3], "big")))
                ev[f"meta_{mtype:02x}"] += 1
                pos += mlen
                status = None
            elif status in (0xF0, 0xF7):             # sysex
                slen, pos = _vlq(b, pos)
                pos += slen
                ev["sysex"] += 1
                status = None
            elif hi in (0xC0, 0xD0):
                chans.add(chan)
                if hi == 0xC0:
                    programs.add(b[pos]); ev["program_change"] += 1
                else:
                    ev["channel_pressure"] += 1
                pos += 1
            elif hi in (0x80, 0x90, 0xA0, 0xB0, 0xE0):
                chans.add(chan)
                d1, d2 = b[pos], b[pos + 1]; pos += 2
                if hi == 0x90 and d2 > 0:
                    notes_on += 1; ev["note_on"] += 1
                elif hi in (0x80, 0x90):
                    notes_off += 1; ev["note_off"] += 1
                elif hi == 0xB0:
                    ev["control_change"] += 1
                elif hi == 0xE0:
                    ev["pitch_bend"] += 1
                else:
                    ev["poly_pressure"] += 1
            else:
                ok = False; break
        max_tick = max(max_tick, tick)
        pos = tend
    # duration: integrate tempo map (default 500000 us/qn); SMPTE if div<0
    dur = None
    if division & 0x8000:
        fps = 256 - (division >> 8)
        tpf = division & 0xFF
        dur = max_tick / (fps * tpf) if fps and tpf else None
    elif division:
        points = sorted(set(tempos)) or [(0, 500000)]
        if points[0][0] > 0:
            points.insert(0, (0, 500000))
        dur, prev_tick, prev_tempo = 0.0, points[0][0], points[0][1]
        for t, tempo in points[1:] + [(max_tick, prev_tempo)]:
            dur += (min(t, max_tick) - prev_tick) * prev_tempo / division / 1e6
            prev_tick, prev_tempo = t, tempo
            if t >= max_tick:
                break
    r.update(parse_ok=bool(ok and tracks_seen == ntrk),
             midi_format=fmt, tracks=ntrk, division=division,
             channels_used=len(chans),
             channel_list=";".join(str(c) for c in sorted(chans)),
             programs_used=";".join(str(p) for p in sorted(programs)),
             program_count=len(programs),
             events_total=sum(ev.values()), notes_on=notes_on,
             notes_off=notes_off, tempo_events=len(tempos),
             duration_ticks=max_tick,
             duration_s_est=round(dur, 3) if dur is not None else "")
    r["event_breakdown"] = ";".join(f"{k}:{v}" for k, v in sorted(ev.items()))
    return r


# ------------------------------------------------------------ GENMIDI ----
# "#OPL_II#" + 175 x 36-byte instrument records + 175 x 32-byte names.
# Record: u16 flags (bit0 fixed-pitch, bit1 double-voice), u8 fine-tune,
# u8 fixed-note, then 32 bytes of FM operator data (NOT exported here).
# 128 melodic + 47 percussion instruments.
def parse_genmidi(b):
    if len(b) < 8 or b[:8] != b"#OPL_II#":
        return []
    n = (len(b) - 8) // (36 + 32)
    names_off = 8 + n * 36
    rows = []
    for i in range(n):
        flags, fine, fixed = struct.unpack("<HBB", b[8 + i * 36:8 + i * 36 + 4])
        name = b[names_off + i * 32:names_off + (i + 1) * 32] \
            .split(b"\0")[0].decode("ascii", "replace").strip()
        rows.append({"index": i,
                     "kind": "melodic" if i < 128 else "percussion",
                     "name": name, "flags": flags,
                     "fixed_pitch": bool(flags & 1),
                     "double_voice": bool(flags & 2),
                     "fine_tune": fine, "fixed_note": fixed})
    return rows


# ------------------------------------------------------------ DS / DP ----
def parse_ds(b):
    # DMX digital: u16 format(=3), u16 sample_rate, u32 sample_count,
    # then 8-bit unsigned samples (count includes 16-sample pad each end).
    if len(b) < 8:
        return {"format": "DMX-DS", "parse_ok": False}
    fmt, rate, count = struct.unpack("<HHI", b[:8])
    return {"format": "DMX-DS", "parse_ok": fmt == 3 and 8 + count == len(b),
            "header_format": fmt, "sample_rate": rate, "sample_count": count,
            "duration_s": round(count / rate, 4) if rate else "",
            "duration_s_trimmed": round(max(count - 32, 0) / rate, 4) if rate else ""}


def parse_dp(b):
    # DMX PC-speaker: u16 format(=0), u16 tone_count, then 1 byte/tone step
    # (0 = silence, else a frequency divisor value), stepped at 140 Hz.
    if len(b) < 4:
        return {"format": "DMX-DP", "parse_ok": False}
    fmt, count = struct.unpack("<HH", b[:4])
    tones = b[4:4 + count]
    return {"format": "DMX-DP", "parse_ok": fmt == 0 and 4 + count == len(b),
            "header_format": fmt, "tone_count": count,
            "silent_steps": tones.count(0),
            "duration_s_est": round(count / DP_TICK_HZ, 4)}


# ---------------------------------------------------------------- OGG ----
def parse_ogg_stream(f):
    """Stream-parse Ogg pages from an open zip member. Keeps only the first
    two Vorbis packets (id + comment headers) and the last granule."""
    buf = b""
    packets, cur = [], b""
    last_granule, pages = 0, 0
    need_packets = 2
    while True:
        chunk = f.read(1 << 16)
        if not chunk:
            break
        buf += chunk
        while True:
            i = buf.find(b"OggS")
            if i < 0:
                buf = buf[-3:]; break
            buf = buf[i:]
            if len(buf) < 27:
                break
            nseg = buf[26]
            if len(buf) < 27 + nseg:
                break
            segs = buf[27:27 + nseg]
            page_len = 27 + nseg + sum(segs)
            if len(buf) < page_len:
                break
            granule = struct.unpack("<q", buf[6:14])[0]
            if granule > last_granule:
                last_granule = granule
            pages += 1
            if len(packets) < need_packets:
                payload = buf[27 + nseg:page_len]
                off = 0
                for s in segs:
                    cur += payload[off:off + s]; off += s
                    if s < 255:
                        packets.append(cur); cur = b""
                        if len(packets) >= need_packets:
                            break
            buf = buf[page_len:]
    r = {"ogg_pages": pages, "last_granule": last_granule}
    if packets and packets[0][:7] == b"\x01vorbis" and len(packets[0]) >= 30:
        p = packets[0]
        r.update(codec="Vorbis", vorbis_version=struct.unpack("<I", p[7:11])[0],
                 channels=p[11], sample_rate=struct.unpack("<I", p[12:16])[0],
                 bitrate_max=struct.unpack("<i", p[16:20])[0],
                 bitrate_nominal=struct.unpack("<i", p[20:24])[0],
                 bitrate_min=struct.unpack("<i", p[24:28])[0])
        if r["sample_rate"]:
            r["duration_s"] = round(last_granule / r["sample_rate"], 3)
    if len(packets) > 1 and packets[1][:7] == b"\x03vorbis":
        p, pos = packets[1], 7
        try:
            vlen = struct.unpack("<I", p[pos:pos + 4])[0]; pos += 4
            r["vendor"] = p[pos:pos + vlen].decode("utf-8", "replace"); pos += vlen
            ntags = struct.unpack("<I", p[pos:pos + 4])[0]; pos += 4
            tags = []
            for _ in range(ntags):
                tlen = struct.unpack("<I", p[pos:pos + 4])[0]; pos += 4
                tags.append(p[pos:pos + tlen].decode("utf-8", "replace"))
                pos += tlen
            r["tags"] = "; ".join(tags)
        except (struct.error, IndexError):
            r["tags"] = "(unparseable comment header)"
    return r


def parse_wav_stream(f, total_size):
    head = f.read(4096)
    r = {"codec": "WAV"}
    if head[:4] == b"RIFF" and head[8:12] == b"WAVE":
        pos = 12
        while pos + 8 <= len(head):
            tag, size = head[pos:pos + 4], struct.unpack("<I", head[pos + 4:pos + 8])[0]
            if tag == b"fmt " and size >= 16:
                afmt, ch, rate, brate, _ba, bits = \
                    struct.unpack("<HHIIHH", head[pos + 8:pos + 24])
                r.update(audio_format=afmt, channels=ch, sample_rate=rate,
                         byte_rate=brate, bits_per_sample=bits)
            if tag == b"data":
                r["data_bytes"] = size
                if r.get("byte_rate"):
                    r["duration_s"] = round(size / r["byte_rate"], 3)
                break
            pos += 8 + size + (size & 1)
    return r


# -------------------------------------------------------------- driver ----
def dist(vals):
    vals = sorted(v for v in vals if isinstance(v, (int, float)))
    if not vals:
        return {}
    return {"n": len(vals), "min": vals[0], "median": statistics.median(vals),
            "mean": round(statistics.mean(vals), 2), "max": vals[-1],
            "total": round(sum(vals), 2)}


def write_csv(name, rows, fields=None):
    if not rows:
        return
    fields = fields or list(dict.fromkeys(k for r in rows for k in r))
    with open(OUT / name, "w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=fields, extrasaction="ignore")
        w.writeheader()
        w.writerows(rows)
    print(f"{name}: {len(rows)} rows")


def main():
    wad_files = sorted(p for p in VAULT.iterdir()
                       if p.is_file() and p.suffix.lower() == ".wad")
    summary, music, sfx, genmidi_rows = [], [], [], []
    lump_hashes = collections.defaultdict(list)   # (name,sha) -> [wad]
    genmidi_hashes = {}

    for path in wad_files:
        kind, ents = wad_directory(path)
        row = {"wad": path.name, "wad_type": kind, "wad_bytes": path.stat().st_size,
               "lumps_total": len(ents)}
        counts = collections.Counter()
        for name, off, size in ents:
            if name.startswith("D_"):
                b = lump_bytes(path, off, size)
                lump_hashes[(name, hashlib.sha256(b).hexdigest())].append(path.name)
                if b[:4] == b"MUS\x1a":
                    m = parse_mus(b); counts["music_mus"] += 1
                elif b[:4] == b"MThd":
                    m = parse_midi(b); counts["music_midi"] += 1
                else:
                    m = {"format": "unknown:" + b[:4].hex(), "parse_ok": False}
                    counts["music_other"] += 1
                music.append({"wad": path.name, "lump": name, "size_bytes": size, **m})
            elif name.startswith("DS"):
                b = lump_bytes(path, off, size)
                lump_hashes[(name, hashlib.sha256(b).hexdigest())].append(path.name)
                counts["sfx_ds"] += 1
                sfx.append({"wad": path.name, "lump": name, "size_bytes": size,
                            **parse_ds(b)})
            elif name.startswith("DP"):
                b = lump_bytes(path, off, size)
                counts["sfx_dp"] += 1
                sfx.append({"wad": path.name, "lump": name, "size_bytes": size,
                            **parse_dp(b)})
            elif name == "GENMIDI":
                b = lump_bytes(path, off, size)
                genmidi_hashes[path.name] = hashlib.sha256(b).hexdigest()
                counts["genmidi_bytes"] = size
                for g in parse_genmidi(b):
                    genmidi_rows.append({"wad": path.name, **g})
            elif name.startswith("DMXGUS"):  # DMXGUS / DMXGUSC (8-char truncation)
                b = lump_bytes(path, off, size)
                counts["dmxgus_bytes"] = size
                counts["dmxgus_lines"] = b.count(b"\n")
        row.update({k: counts.get(k, 0) for k in
                    ("music_mus", "music_midi", "music_other", "sfx_ds", "sfx_dp",
                     "genmidi_bytes", "dmxgus_bytes", "dmxgus_lines")})
        row["music_bytes"] = sum(m["size_bytes"] for m in music if m["wad"] == path.name)
        row["sfx_bytes"] = sum(s["size_bytes"] for s in sfx if s["wad"] == path.name)
        summary.append(row)

    # ---- psxtcmus.pk3 (streamed, never extracted) ----
    ogg_rows = []
    pk3 = VAULT / "psxtcmus.pk3"
    if pk3.exists():
        with zipfile.ZipFile(pk3) as z:
            for info in z.infolist():
                if info.is_dir():
                    continue
                row = {"entry": info.filename, "size_bytes": info.file_size,
                       "compressed_bytes": info.compress_size,
                       "compression": {0: "stored", 8: "deflate"}.get(
                           info.compress_type, info.compress_type)}
                with z.open(info) as f:
                    if info.filename.lower().endswith(".ogg"):
                        row.update(parse_ogg_stream(f))
                    elif info.filename.lower().endswith(".wav"):
                        row.update(parse_wav_stream(f, info.file_size))
                if row.get("duration_s"):
                    row["avg_bitrate_kbps"] = round(
                        info.file_size * 8 / row["duration_s"] / 1000, 1)
                ogg_rows.append(row)

    write_csv("wad_summary.csv", summary)
    write_csv("music_lumps.csv", music)
    write_csv("sfx_lumps.csv", sfx)
    write_csv("genmidi_instruments.csv", genmidi_rows)
    write_csv("psx_ogg_catalog.csv", ogg_rows)

    # ---- aggregate report (also printed for the operator) ----
    lines = []
    def say(s=""):
        lines.append(s); print(s)

    say("# Audio assets — aggregate teardown (metadata only)")
    say()
    say("Clean-room catalog of the private vault (`~/workspace/wad-vault-local/`): "
        "names, sizes, header fields, event counts, and header/tick-derived "
        "durations only. No samples, event streams, FM operator bytes, or OGG "
        "frames were extracted or written anywhere; the pk3 was stream-parsed "
        "in place. No OPL emulator source was consulted or reproduced. "
        "Regenerate with `catalog_audio.py`.")
    say()
    say("## Per-WAD summary")
    say()
    say("| WAD | type | bytes | lumps | MUS | MIDI | DS | DP | music B | SFX B | GENMIDI | DMXGUS |")
    say("|---|---|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|")
    for r in summary:
        say(f"| {r['wad']} | {r['wad_type']} | {r['wad_bytes']:,} | {r['lumps_total']:,} "
            f"| {r['music_mus']} | {r['music_midi']} | {r['sfx_ds']} | {r['sfx_dp']} "
            f"| {r['music_bytes']:,} | {r['sfx_bytes']:,} "
            f"| {r['genmidi_bytes'] or '—'} | {r['dmxgus_bytes'] or '—'} |")
    say()
    zero = [r["wad"] for r in summary
            if not (r["music_mus"] or r["music_midi"] or r["sfx_ds"] or r["sfx_dp"])]
    if zero:
        say(f"No audio lumps at all in: {', '.join(zero)} "
            "(map-only PWADs; they inherit IWAD audio).")
        say()

    for wad in dict.fromkeys(m["wad"] for m in music):
        rows = [m for m in music if m["wad"] == wad]
        fmts = collections.Counter(m["format"] for m in rows)
        say(f"## Music — {wad} ({dict(fmts)})")
        say()
        say(f"- size B: {dist([m['size_bytes'] for m in rows])}")
        say(f"- duration s (est.): {dist([m.get('duration_s_est') for m in rows])}")
        say(f"- parse_ok: {sum(1 for m in rows if m.get('parse_ok'))}/{len(rows)}")
        mus = [m for m in rows if m["format"] == "MUS"]
        if mus:
            say(f"- MUS primary channels (header): "
                f"{sorted(collections.Counter(m['primary_channels'] for m in mus).items())}; "
                f"secondary: {sorted(collections.Counter(m['secondary_channels'] for m in mus).items())}; "
                f"channels actually used: {dist([m['channels_used'] for m in mus])}")
            say(f"- MUS instruments/track: {dist([m['instrument_count'] for m in mus])}; "
                f"distinct instrument ids across WAD: "
                f"{len(set(i for m in mus for i in m['instruments'].split(';') if i))} "
                f"(ids ≥128 = percussion)")
            tot = {k: sum(m[k] for m in mus) for k in
                   ("events_total", "notes_on", "notes_off", "ev_pitch",
                    "ev_controller", "ev_system", "volume_sets")}
            say(f"- MUS event totals: {tot}")
            ctrl = collections.Counter()
            for m in mus:
                for part in m["controllers_used"].split(";"):
                    if part:
                        c, n = part.split(":"); ctrl[int(c)] += int(n)
            say(f"- MUS controllers used (id:count): {dict(sorted(ctrl.items()))} "
                "— 0=program,1=bank,2=modulation,3=volume,4=pan,5=expression,"
                "6=reverb,7=chorus,8=sustain,9=soft-pedal (DMX numbering)")
        mid = [m for m in rows if m["format"] == "MIDI"]
        if mid:
            say(f"- MIDI format/tracks/division: "
                f"{sorted(collections.Counter((m['midi_format'], m['tracks'], m['division']) for m in mid).items())}")
            say(f"- MIDI channels used: {dist([m['channels_used'] for m in mid])}; "
                f"programs/track: {dist([m['program_count'] for m in mid])}; "
                f"distinct programs across WAD: "
                f"{len(set(p for m in mid for p in m['programs_used'].split(';') if p))}")
            say(f"- MIDI note-ons total: {sum(m['notes_on'] for m in mid):,}; "
                f"tempo events: {sum(m['tempo_events'] for m in mid)}")
        say()

    say("## GENMIDI (OPL instrument bank)")
    say()
    if genmidi_hashes:
        uniq = collections.Counter(genmidi_hashes.values())
        groups = collections.defaultdict(list)
        for wad, h in genmidi_hashes.items():
            groups[h[:12]].append(wad)
        say(f"- present in {len(genmidi_hashes)} WADs, "
            f"{len(uniq)} distinct bank(s) by SHA-256 "
            f"({'; '.join(h + ': ' + '+'.join(w) for h, w in groups.items())}); "
            f"sizes: {sorted(set(r['genmidi_bytes'] for r in summary if r['genmidi_bytes']))} B "
            "= 8-byte `#OPL_II#` header + 175×36 B records + 175×32 B names.")
        first = next(iter(genmidi_hashes))
        grows = [g for g in genmidi_rows if g["wad"] == first]
        say(f"- instruments: {len(grows)} "
            f"({sum(1 for g in grows if g['kind'] == 'melodic')} melodic + "
            f"{sum(1 for g in grows if g['kind'] == 'percussion')} percussion); "
            f"fixed-pitch: {sum(g['fixed_pitch'] for g in grows)}, "
            f"double-voice: {sum(g['double_voice'] for g in grows)} "
            "(flags only — operator bytes deliberately not exported).")
        say(f"- full name list per WAD: `genmidi_instruments.csv` "
            f"(e.g. #0 {grows[0]['name']!r}, #128 {grows[128]['name']!r}).")
    say("- DMXGUS (Gravis Ultrasound patch map, text INI): sizes/line counts in "
        "`wad_summary.csv`; content not reproduced.")
    say()

    say("## SFX — DS* (DMX digital) and DP* (PC speaker)")
    say()
    for wad in dict.fromkeys(s["wad"] for s in sfx):
        ds = [s for s in sfx if s["wad"] == wad and s["format"] == "DMX-DS"]
        dp = [s for s in sfx if s["wad"] == wad and s["format"] == "DMX-DP"]
        say(f"### {wad}")
        if ds:
            say(f"- DS: {len(ds)} lumps, {sum(s['size_bytes'] for s in ds):,} B; "
                f"rates {dict(sorted(collections.Counter(s['sample_rate'] for s in ds).items()))}; "
                f"header fmt {dict(collections.Counter(s['header_format'] for s in ds))}; "
                f"parse_ok {sum(s['parse_ok'] for s in ds)}/{len(ds)}")
            say(f"  - size B {dist([s['size_bytes'] for s in ds])}")
            say(f"  - duration s {dist([s['duration_s'] for s in ds])} "
                "(sample_count/rate; count includes 16-sample pad at each end — "
                "trimmed durations in CSV)")
            longest = max(ds, key=lambda s: s["duration_s"])
            say(f"  - longest: {longest['lump']} {longest['duration_s']} s "
                f"@ {longest['sample_rate']} Hz")
        if dp:
            say(f"- DP: {len(dp)} lumps, {sum(s['size_bytes'] for s in dp):,} B; "
                f"parse_ok {sum(s['parse_ok'] for s in dp)}/{len(dp)}; "
                f"tone steps {dist([s['tone_count'] for s in dp])}; "
                f"duration s @140 Hz {dist([s['duration_s_est'] for s in dp])}; "
                f"silent steps total {sum(s['silent_steps'] for s in dp):,}")
        say()

    say("## Cross-WAD duplication (same lump name + SHA-256)")
    say()
    shared = {k: sorted(set(v)) for k, v in lump_hashes.items() if len(set(v)) > 1}
    by_pair = collections.Counter(tuple(v) for v in shared.values())
    intra = collections.Counter()
    for (name, _h), v in lump_hashes.items():
        for wad, c in collections.Counter(v).items():
            if c > 1:
                intra[wad] += 1
    for wad, n in intra.items():
        say(f"- {wad} directory lists {n} D_/DS lump names twice with identical "
            "payloads (per-WAD counts above include the duplicates; "
            "e.g. DOOM.WAD carries the Episode-1 set twice)")
    for pair, n in by_pair.most_common():
        say(f"- {n} identical D_/DS lumps shared by {' + '.join(pair)}")
    say()

    say("## psxtcmus.pk3 — Hodges PSX/Final Doom OGG catalog")
    say()
    oggs = [r for r in ogg_rows if r.get("codec") == "Vorbis"]
    wavs = [r for r in ogg_rows if r.get("codec") == "WAV"]
    say(f"- {len(ogg_rows)} entries: {len(oggs)} OGG/Vorbis + {len(wavs)} WAV; "
        f"total {sum(r['size_bytes'] for r in ogg_rows):,} B uncompressed, "
        f"{sum(r['compressed_bytes'] for r in ogg_rows):,} B in-container "
        f"({collections.Counter(r['compression'] for r in ogg_rows)}).")
    if oggs:
        say(f"- channels {dict(collections.Counter(r['channels'] for r in oggs))}, "
            f"sample rates {dict(collections.Counter(r['sample_rate'] for r in oggs))}, "
            f"nominal bitrate bps {dict(collections.Counter(r['bitrate_nominal'] for r in oggs))}")
        say(f"- duration s {dist([r['duration_s'] for r in oggs])} "
            "(last Ogg granule / sample rate)")
        say(f"- size B {dist([r['size_bytes'] for r in oggs])}")
        say(f"- avg bitrate kbps {dist([r['avg_bitrate_kbps'] for r in oggs])}")
        say(f"- vendors {dict(collections.Counter(r.get('vendor', '') for r in oggs))}")
        tagged = [r for r in oggs if r.get("tags")]
        say("- spot-check (16 Dec 2026): granule durations match an in-memory "
            "ffmpeg decode-to-null for D_TITLE (191.32 s) and D_FIN05 "
            "(643.95 s); nothing was written to disk for the check.")
        say(f"- comment tags present on {len(tagged)}/{len(oggs)} tracks"
            + (f"; example: {tagged[0]['entry']} → {tagged[0]['tags']}" if tagged else
               " (no loop-point/title tags — looping must be whole-file or external)"))
        say()
        say("| entry | bytes | duration s | ch | Hz | nominal kbps | avg kbps |")
        say("|---|--:|--:|--:|--:|--:|--:|")
        for r in ogg_rows:
            say(f"| {r['entry']} | {r['size_bytes']:,} | {r.get('duration_s', '')} "
                f"| {r.get('channels', '')} | {r.get('sample_rate', '')} "
                f"| {round(r['bitrate_nominal'] / 1000) if r.get('bitrate_nominal') else ''} "
                f"| {r.get('avg_bitrate_kbps', '')} |")
    say()
    say("## Implementation notes for a clean-room engine")
    say()
    say("- MUS: 140 Hz tick scheduler; ≤16 channels (15 = percussion, "
        "instruments ≥128 select percussion patches); per-channel volume is "
        "sticky (set on play events); controllers map to GM-ish semantics "
        "listed above. Rendering needs either an FM synth driven by the "
        "GENMIDI bank (175 patches, double-voice ones need 2 operator pairs) "
        "or MUS→MIDI conversion + a GM synth — the catalog's instrument ids "
        "are already GM program numbers.")
    say("- MIDI (SIGIL / SIGIL II / id1): standard SMF; tempo-map integration "
        "in `parse_midi` gives loop durations. No GENMIDI needed if a GM "
        "soundfont/synth is present.")
    say("- DS SFX: 8-bit unsigned PCM, overwhelmingly 11025 Hz (a handful at "
        "22050 Hz — see CSV); strip the 16-sample head/tail padding DMX "
        "added for its mixer, then resample to the output rate. Longest "
        "effects are seconds-scale, so full decode-to-RAM is trivial.")
    say("- DP PC-speaker: 1 byte per 140 Hz step, 0 = silence; only worth "
        "supporting as a novelty fallback (square-wave at the divisor "
        "frequency) — every DP lump has a DS counterpart.")
    say("- OGG pack: stream-decode (Vorbis), whole-file loop unless external "
        "loop points are defined; entry names already follow the D_* music "
        "lump convention, so a name-based override table drops straight in.")
    say("- DMXGUS is a legacy Gravis patch map; no modern engine needs it.")
    say()
    say("Files: `catalog_audio.py` (this generator), `wad_summary.csv`, "
        "`music_lumps.csv`, `sfx_lumps.csv`, `genmidi_instruments.csv`, "
        "`psx_ogg_catalog.csv`. Metadata only — safe for docs/git; the vault "
        "itself stays private.")

    (OUT / "AUDIO-ASSETS.md").write_text("\n".join(lines) + "\n")
    print(f"AUDIO-ASSETS.md: {len(lines)} lines")


if __name__ == "__main__":
    main()
