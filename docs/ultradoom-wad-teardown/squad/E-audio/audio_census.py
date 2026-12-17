#!/usr/bin/env python3
"""UltraDooM Team E audio census: names/sizes/structure aggregates ONLY.

Reads DOOM.WAD (personal vault copy, chmod 600) in memory, parses the lump
directory, MUS headers/event-type aggregates, and DMX SFX headers.
Emits CSV/JSON of names, sizes, hashes, counts, durations. It never writes
any lump payload, note sequence, or sample data. Route B clean-room.
"""
import collections, csv, hashlib, json, struct, sys
from pathlib import Path

WAD = Path(sys.argv[1]) if len(sys.argv) > 1 else Path.home() / "workspace/wad-vault-local/DOOM.WAD"
OUT = Path(__file__).resolve().parent
MUS_TICK_HZ = 140  # MUS fixed tick; no tempo events exist in the format

# --- SFX taxonomy (name-derived; every DS* must be mapped or the run fails) ---
SFX_CAT = {}
def _cat(cat, sub, names):
    for n in names.split(): SFX_CAT[n] = (cat, sub)
_cat("weapon", "fire", "DSPISTOL DSSHOTGN DSRLAUNC DSFIRSHT DSPLASMA DSBFG")
_cat("weapon", "mechanism", "DSSGCOCK DSSAWUP DSSAWIDL DSSAWFUL DSWPNUP")
_cat("weapon", "impact", "DSSAWHIT DSRXPLOD DSFIRXPL DSPUNCH")
_cat("monster", "sight", "DSPOSIT1 DSPOSIT2 DSPOSIT3 DSBGSIT1 DSBGSIT2 DSSGTSIT DSBRSSIT DSCACSIT DSCYBSIT DSSPISIT")
_cat("monster", "death", "DSPODTH1 DSPODTH2 DSPODTH3 DSBGDTH1 DSBGDTH2 DSSGTDTH DSBRSDTH DSCACDTH DSCYBDTH DSSPIDTH DSSKLDTH")
_cat("monster", "active", "DSPOSACT DSBGACT DSDMACT")
_cat("monster", "pain", "DSDMPAIN DSPOPAIN")
_cat("monster", "attack", "DSSGTATK DSCLAW DSSKLATK")
_cat("monster", "movement", "DSHOOF DSMETAL")
_cat("door", "door", "DSDOROPN DSDORCLS DSBDOPN DSBDCLS")
_cat("pickup", "pickup", "DSITEMUP DSGETPOW DSITMBK")
_cat("world", "switch_platform", "DSSTNMOV DSSWTCHN DSSWTCHX DSPSTART DSPSTOP")
_cat("world", "teleport_explosion_gib", "DSTELEPT DSBAREXP DSSLOP")
_cat("player_ui", "player", "DSPLPAIN DSPLDETH DSPDIEHI DSOOF DSNOWAY DSTINK")
# DSWPNUP is weapon-pickup by use; move it to pickup for the category map.
SFX_CAT["DSWPNUP"] = ("pickup", "weapon_pickup")

OPS = {  # Operations Master Plan v2 splits (Op6 shown for E4M7/E4M8 context)
    "Op1": "E1M1 E1M2 E1M3 E1M9 E1M4 E1M5".split(),
    "Op2": "E1M6 E1M7 E1M8 E2M1 E2M2 E2M3 E2M4".split(),
    "Op3": "E2M5 E2M9 E2M6 E2M7 E2M8 E3M1 E3M2".split(),
    "Op4": "E3M3 E3M4 E3M5 E3M6 E3M9 E3M7 E3M8".split(),
    "Op5": "E4M1 E4M2 E4M9 E4M3 E4M4 E4M5 E4M6".split(),
    "Op6(part)": "E4M7 E4M8".split(),
}
MAP_OP = {m: op for op, ms in OPS.items() for m in ms}

def parse_mus(b):
    """Aggregate-only MUS walk: counts/duration/channels, no note sequence kept."""
    assert b[:4] == b"MUS\x1a", "not MUS"
    score_len, score_start, hdr_ch, sec_ch, instr_cnt, _ = struct.unpack("<6H", b[4:16])
    pos, end = score_start, score_start + score_len
    types, chans, ticks, perc_notes, melodic_notes = collections.Counter(), set(), 0, 0, 0
    while pos < end:
        desc = b[pos]; pos += 1
        last, et, chan = desc & 0x80, (desc >> 4) & 7, desc & 15
        types[et] += 1; chans.add(chan)
        if et == 0: pos += 1                                   # release
        elif et == 1:                                          # press (+velocity?)
            if b[pos] & 0x80: pos += 1
            pos += 1
            if chan == 15: perc_notes += 1
            else: melodic_notes += 1
        elif et in (2, 3): pos += 1                            # pitch wheel / system
        elif et == 4: pos += 2                                 # controller
        elif et == 6: break                                    # score end
        else: raise ValueError(f"unknown MUS event type {et}")
        if last:
            delay = 0
            while True:
                x = b[pos]; pos += 1; delay = (delay << 7) | (x & 0x7F)
                if not x & 0x80: break
            ticks += delay
    assert pos == end == len(b), (pos, end, len(b))
    return dict(score_len=score_len, score_start=score_start, header_channels=hdr_ch,
                secondary_channels=sec_ch, instrument_count=instr_cnt,
                duration_ticks=ticks, duration_s=round(ticks / MUS_TICK_HZ, 3),
                events_total=sum(types.values()), note_on=types[1], note_off=types[0],
                pitch_wheel=types[2], controller=types[4], system=types[3],
                channels_used=len(chans), percussion_channel=15 in chans,
                percussion_notes=perc_notes, melodic_notes=melodic_notes,
                notes_per_s=round(types[1] / (ticks / MUS_TICK_HZ), 2) if ticks else 0)

def main():
    data = WAD.read_bytes()
    kind, n, dir_off = struct.unpack("<4sii", data[:12])
    ents = []
    for i in range(n):
        o, s, name = struct.unpack("<ii8s", data[dir_off + i*16: dir_off + (i+1)*16])
        ents.append((i, name.split(b"\0")[0].decode("ascii"), o, s))
    audio = [e for e in ents if e[1].startswith(("D_", "DS", "DP")) or e[1] in ("GENMIDI", "DMXGUS", "DMXGUSC")]
    by_name = collections.defaultdict(list)
    for e in audio: by_name[e[1]].append(e)
    def lump(name):  # last directory occurrence (engine lookup convention)
        i, _, o, s = by_name[name][-1]; return data[o:o+s]
    def sha(name): return hashlib.sha256(lump(name)).hexdigest()
    dup_identical = {k: len({hashlib.sha256(data[o:o+s]).hexdigest() for _, _, o, s in v}) == 1
                     for k, v in by_name.items()}

    # 1. every audio directory entry (names/sizes only)
    with open(OUT / "audio-entries.csv", "w", newline="") as f:
        w = csv.writer(f); w.writerow(["dir_index", "lump_name", "size_bytes", "kind", "occurrence", "occurrences_total"])
        seen = collections.Counter()
        for i, name, o, s in audio:
            seen[name] += 1
            k = "music" if name.startswith("D_") else "sfx_ds" if name.startswith("DS") else \
                "sfx_dp_pcspeaker" if name.startswith("DP") else "bank"
            w.writerow([i, name, s, k, seen[name], len(by_name[name])])

    # 2. music census (unique names) + MUS structure aggregates
    music = sorted(k for k in by_name if k.startswith("D_"))
    mus_rows = []
    for name in music:
        b = lump(name); st = parse_mus(b)
        mus_rows.append(dict(lump_name=name, size_bytes=len(b), entries=len(by_name[name]),
                             duplicates_hash_identical=dup_identical[name], format_sniff="MUS",
                             sha256=sha(name), **st))
    with open(OUT / "music-census.csv", "w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(mus_rows[0])); w.writeheader(); w.writerows(mus_rows)

    # 3. per-map music mapping E1-E4 (+ non-map slots). E4 reuse is explicit:
    #    no D_E4M* lumps exist and E4 introduces no new tracks; the vanilla
    #    assignment table reuses earlier-episode lumps in a shuffled order
    #    (NOT E4Mx -> D_E1Mx sequential; that earlier-lane claim is wrong).
    #    Table cross-checked against DoomWiki "Doom music" track listing
    #    (accessed 16 Dec 2026); blank MUS cells there read as "lump above".
    E4 = {1: "D_E3M4", 2: "D_E3M2", 3: "D_E3M3", 4: "D_E1M5", 5: "D_E2M7",
          6: "D_E2M4", 7: "D_E2M6", 8: "D_E2M5", 9: "D_E1M9"}
    with open(OUT / "map-music-mapping.csv", "w", newline="") as f:
        w = csv.writer(f)
        w.writerow(["slot", "operation", "music_lump", "size_bytes", "duration_s", "reuse_of", "evidence"])
        dur = {r["lump_name"]: r["duration_s"] for r in mus_rows}
        size = {r["lump_name"]: r["size_bytes"] for r in mus_rows}
        for ep in (1, 2, 3, 4):
            for m in range(1, 10):
                slot = f"E{ep}M{m}"
                lump_name = f"D_E{ep}M{m}" if ep < 4 else E4[m]
                reuse = "" if ep < 4 else f"reuses {lump_name} (no D_E4M{m} lump exists; E4 adds no new tracks)"
                ev = "lump name = map slot (directory)" if ep < 4 else \
                     "directory: no D_E4M* lumps; vanilla assignment table (DoomWiki track listing)"
                w.writerow([slot, MAP_OP[slot], lump_name, size[lump_name], dur[lump_name], reuse, ev])
        for slot, lump_name, ev in [("TITLE", "D_INTRO", "name convention"),
                                    ("TITLE_ALT_OPL", "D_INTROA", "OPL/AdLib title variant (DoomWiki note)"),
                                    ("INTERMISSION", "D_INTER", "name convention"),
                                    ("VICTORY", "D_VICTOR", "name convention"),
                                    ("FINALE_BUNNY", "D_BUNNY", "name convention")]:
            w.writerow([slot, "-", lump_name, size[lump_name], dur[lump_name], "", ev])

    # 4. SFX census (unique DS*) with DMX header stats + category map
    ds = sorted(k for k in by_name if k.startswith("DS"))
    unmapped = [k for k in ds if k not in SFX_CAT]
    assert not unmapped, f"unmapped SFX: {unmapped}"
    sfx_rows = []
    for name in ds:
        b = lump(name)
        fmt, rate, declared = struct.unpack("<HHI", b[:8])
        audible = declared - 32  # 16-byte pads each end
        cat, sub = SFX_CAT[name]
        sfx_rows.append(dict(lump_name=name, category=cat, subcategory=sub, size_bytes=len(b),
                             entries=len(by_name[name]), duplicates_hash_identical=dup_identical[name],
                             dmx_format=fmt, sample_rate_hz=rate, declared_samples_incl_pads=declared,
                             audible_samples=audible, duration_s=round(audible / rate, 4),
                             size_check_ok=(len(b) == 8 + declared), sha256=sha(name),
                             dp_counterpart=("DP" + name[2:]) in by_name))
    with open(OUT / "sfx-census.csv", "w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(sfx_rows[0])); w.writeheader(); w.writerows(sfx_rows)

    agg = collections.defaultdict(list)
    for r in sfx_rows: agg[(r["category"], r["subcategory"])].append(r)
    with open(OUT / "sfx-category-map.csv", "w", newline="") as f:
        w = csv.writer(f)
        w.writerow(["category", "subcategory", "unique_lumps", "unique_bytes", "total_duration_s",
                    "min_duration_s", "max_duration_s", "sample_rates_hz", "lumps"])
        for (cat, sub), rs in sorted(agg.items()):
            w.writerow([cat, sub, len(rs), sum(r["size_bytes"] for r in rs),
                        round(sum(r["duration_s"] for r in rs), 3),
                        min(r["duration_s"] for r in rs), max(r["duration_s"] for r in rs),
                        ";".join(str(x) for x in sorted({r["sample_rate_hz"] for r in rs})),
                        " ".join(sorted(r["lump_name"] for r in rs))])

    # 5. summary
    def tot(names): return sum(len(lump(k)) for k in names)
    dp = sorted(k for k in by_name if k.startswith("DP"))
    summary = dict(
        wad=WAD.name, wad_bytes=len(data), wad_kind=kind.decode(), lumps_total=n,
        wad_sha256=hashlib.sha256(data).hexdigest(),
        audio_entries=len(audio), audio_unique_names=len(by_name),
        duplicate_entries=len(audio) - len(by_name),
        all_duplicates_hash_identical=all(dup_identical.values()),
        music=dict(entries=sum(len(by_name[k]) for k in music), unique=len(music),
                   unique_bytes=tot(music), entry_bytes=sum(s for _, nm, _, s in audio if nm.startswith("D_")),
                   e4_lumps=[k for k in music if k.startswith("D_E4")],
                   duration_s_min=min(r["duration_s"] for r in mus_rows),
                   duration_s_max=max(r["duration_s"] for r in mus_rows),
                   map_track_duration_s_total=round(sum(r["duration_s"] for r in mus_rows
                                                        if r["lump_name"][2] == "E"), 2)),
        sfx_ds=dict(entries=sum(len(by_name[k]) for k in ds), unique=len(ds), unique_bytes=tot(ds),
                    entry_bytes=sum(s for _, nm, _, s in audio if nm.startswith("DS")),
                    sample_rates=sorted({r["sample_rate_hz"] for r in sfx_rows}),
                    dmx_formats=sorted({r["dmx_format"] for r in sfx_rows}),
                    all_size_checks_ok=all(r["size_check_ok"] for r in sfx_rows),
                    total_duration_s=round(sum(r["duration_s"] for r in sfx_rows), 3)),
        sfx_dp=dict(entries=sum(len(by_name[k]) for k in dp), unique=len(dp), unique_bytes=tot(dp),
                    mirrors_ds=all(("DS" + k[2:]) in by_name for k in dp)),
        bank={k: len(lump(k)) for k in ("GENMIDI", "DMXGUS") if k in by_name},
        sfx_by_category={c: sum(1 for r in sfx_rows if r["category"] == c)
                         for c in sorted({r["category"] for r in sfx_rows})},
    )
    (OUT / "summary.json").write_text(json.dumps(summary, indent=1) + "\n")
    print(json.dumps(summary, indent=1))

if __name__ == "__main__":
    main()
