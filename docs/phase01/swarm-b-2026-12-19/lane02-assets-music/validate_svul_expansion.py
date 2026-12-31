#!/usr/bin/env python3
"""Independent validator for out/svul-expansion.wad (does not import
the generator). Checks: WAD directory + name law, PLAYPAL/COLORMAP
hashes vs manifest, PNAMES/TEXTURE1 refs + decoded texture hashes,
picture post walk, flat=4096, sprite feet-anchor, reserved-index
ban, switch-pair/animated-frame/rotation distinctness, Boom
ANIMATED/SWITCHES structure + refs, and an SMF parse mirroring
engine Music.kt MidiParser semantics (format 0/1, tempo meta,
channel 9 -> 15, note pairing, loop closure). Exit 0 = all pass."""
import hashlib, json, struct, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
wad = (ROOT / "out/svul-expansion.wad").read_bytes()
manifest = json.loads((ROOT / "out/manifest.json").read_text())
fails, notes = [], []

def check(cond, msg):
    (notes if cond else fails).append(("PASS " if cond else "FAIL ") + msg)

check(wad[:4] == b"PWAD", "magic PWAD")
count, dir_off = struct.unpack_from("<ii", wad, 4)
check(dir_off + 16 * count == len(wad), f"directory ends at EOF ({count} lumps)")
lumps, order = {}, []
for i in range(count):
    off, size = struct.unpack_from("<ii", wad, dir_off + 16 * i)
    name = wad[dir_off + 16 * i + 8: dir_off + 16 * i + 16].split(b"\x00")[0].decode("ascii")
    check(name == name.upper() and 1 <= len(name) <= 8
          and all(c in "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-" for c in name),
          f"name law {name}")
    check(off + size <= dir_off, f"{name} inside body")
    check(name not in lumps, f"{name} unique (no duplicate lump)")
    lumps[name] = wad[off:off + size]
    order.append(name)
check(hashlib.sha256(wad).hexdigest() == manifest["wad_sha256"], "manifest wad sha256")
check(order == manifest["lump_order"], "manifest lump order")
check(len(lumps["PLAYPAL"]) == 14 * 256 * 3, "PLAYPAL 14x256 RGB")
check(len(lumps["COLORMAP"]) == 34 * 256, "COLORMAP 34x256")
check(hashlib.sha256(lumps["PLAYPAL"]).hexdigest() == manifest["playpal_sha256"],
      "PLAYPAL hash == manifest (lane05-identical palette claim)")
check(hashlib.sha256(lumps["COLORMAP"]).hexdigest() == manifest["colormap_sha256"],
      "COLORMAP hash == manifest")
for marker in ("P_START", "P_END", "F_START", "F_END", "S_START", "S_END"):
    check(marker in lumps and len(lumps[marker]) == 0, f"marker {marker}")
check("SVULA0" not in lumps and "SVULB0" not in lumps,
      "lane05 SVULA0/SVULB0 not duplicated (merge-order contract)")

(pc,) = struct.unpack_from("<i", lumps["PNAMES"], 0)
pnames = [lumps["PNAMES"][4 + 8 * i:12 + 8 * i].split(b"\x00")[0].decode() for i in range(pc)]
check(all(p in lumps for p in pnames), f"all {pc} PNAMES resolve in-file")

def decode_picture(name):
    data = lumps[name]
    w, h, left, top = struct.unpack_from("<hhhh", data, 0)
    rows = [[None] * w for _ in range(h)]
    for x in range(w):
        (off,) = struct.unpack_from("<I", data, 8 + 4 * x)
        check(0 <= off < len(data), f"{name} col{x} offset in lump")
        p, posts = off, 0
        while data[p] != 0xFF:
            td, ln = data[p], data[p + 1]
            check(td + ln <= h, f"{name} col{x} post within height")
            check(data[p + 2] == 0 and data[p + 3 + ln] == 0, f"{name} col{x} post pad bytes")
            for i in range(ln):
                rows[td + i][x] = data[p + 3 + i]
            p += 4 + ln; posts += 1
            if posts > h + 2:
                check(False, f"{name} col{x} post-count guard"); break
    return (w, h, rows), left, top

def indexed_hash(surf):
    w, h, rows = surf
    return hashlib.sha256(bytes(255 if v is None else v
                                for row in rows for v in row)).hexdigest()

def reserved_clean(surf):
    return all(v not in (248, 255) for row in surf[2] for v in row if v is not None)

for name in pnames:
    surf, lo, to = decode_picture(name)
    check(indexed_hash(surf) == manifest["assets"][name]["sha256_indexed"],
          f"{name} {surf[0]}x{surf[1]} decoded == manifest")
    check(reserved_clean(surf), f"{name} no reserved index 248/255")

for name in ("SVULFL02", "SVULFL03"):
    check(len(lumps[name]) == 4096, f"{name} flat exactly 4096 B")
    check(248 not in lumps[name] and 255 not in lumps[name], f"{name} no reserved index")
    check(hashlib.sha256(lumps[name]).hexdigest()
          == manifest["assets"][name]["sha256_indexed"], f"{name} bytes == manifest")

sprite_hashes = {}
for name, a in manifest["assets"].items():
    if a["kind"] != "sprite":
        continue
    surf, lo, to = decode_picture(name)
    sprite_hashes[name] = indexed_hash(surf)
    check((lo, to) == (surf[0] // 2, surf[1]), f"{name} feet-anchor {lo}/{to}")
    check(surf[1] <= 254, f"{name} height <=254")
    check(sprite_hashes[name] == a["sha256_indexed"], f"{name} decoded == manifest")
    check(reserved_clean(surf), f"{name} no reserved index")
rots = [sprite_hashes[f"SVULA{r}"] for r in range(1, 9)]
check(len(set(rots)) == 8, "rotations SVULA1..8 pairwise distinct")
check(sprite_hashes["SVULC0"] != sprite_hashes["SVULD0"], "pulse frames C != D")

# textures: decode via PNAMES and compare to manifest composite hash
data = lumps["TEXTURE1"]
(tc,) = struct.unpack_from("<i", data, 0)
tex_surfs = {}
for i in range(tc):
    (off,) = struct.unpack_from("<i", data, 4 + 4 * i)
    tname = data[off:off + 8].split(b"\x00")[0].decode()
    masked, w, h, _cd, npatch = struct.unpack_from("<ihhih", data, off + 8)
    check(masked == 0 and (w & (w - 1)) == 0, f"{tname} {w}x{h} masked=0 pow2 width")
    rows = [[None] * w for _ in range(h)]
    for j in range(npatch):
        ox, oy, pi, _sd, _cm = struct.unpack_from("<hhhhh", data, off + 22 + 10 * j)
        check(0 <= pi < pc, f"{tname} patch{j} resolves")
        (pw, ph, prows), _, _ = decode_picture(pnames[pi])
        for y in range(ph):
            for x in range(pw):
                v, tx, ty = prows[y][x], ox + x, oy + y
                if v is not None and 0 <= tx < w and 0 <= ty < h:
                    rows[ty][tx] = v
    tex_surfs[tname] = (w, h, rows)
    check(indexed_hash(tex_surfs[tname]) == manifest["assets"][tname]["sha256_indexed"],
          f"{tname} decoded == manifest composite")
    check(reserved_clean(tex_surfs[tname]), f"{tname} no reserved index")

def diff_rows(a, b):
    return [y for y in range(a[1]) if a[2][y] != b[2][y]]

sw_diff = diff_rows(tex_surfs["SVULSW1A"], tex_surfs["SVULSW1B"])
check(sw_diff and all(32 <= y < 96 for y in sw_diff),
      f"switch pair differs only in plate band y32..95 (rows {sw_diff[0]}..{sw_diff[-1]})")
anm = [indexed_hash(tex_surfs[f"SVULANM{i}"]) for i in (1, 2, 3)]
check(len(set(anm)) == 3, "animated frames SVULANM1..3 pairwise distinct")
anm_diff = diff_rows(tex_surfs["SVULANM1"], tex_surfs["SVULANM2"])
check(anm_diff and all(56 <= y < 72 for y in anm_diff),
      "animated diff confined to conduit band y56..71")

# Boom ANIMATED / SWITCHES structure
anim = lumps["ANIMATED"]
check(len(anim) == 24 and anim[-1] == 0xFF, "ANIMATED 1 entry + 0xFF terminator")
check(anim[0] == 1, "ANIMATED entry type=1 (texture)")
last = anim[1:10].split(b"\x00")[0].decode()
first = anim[10:19].split(b"\x00")[0].decode()
(speed,) = struct.unpack_from("<i", anim, 19)
check((first, last) == ("SVULANM1", "SVULANM3") and speed == 8,
      f"ANIMATED {first}..{last} @ {speed} tics/frame")
check(first in tex_surfs and last in tex_surfs, "ANIMATED refs are textures in-file")
sw = lumps["SWITCHES"]
check(len(sw) == 40, "SWITCHES 1 entry + zero terminator entry")
off_n = sw[0:9].split(b"\x00")[0].decode()
on_n = sw[9:18].split(b"\x00")[0].decode()
(ep,) = struct.unpack_from("<h", sw, 18)
check((off_n, on_n, ep) == ("SVULSW1A", "SVULSW1B", 1),
      f"SWITCHES {off_n}->{on_n} episode {ep}")
check(sw[20:] == b"\x00" * 20, "SWITCHES terminator entry zeroed")
check(off_n in tex_surfs and on_n in tex_surfs, "SWITCHES refs are textures in-file")

# ------------------------------------------------------------- music
def parse_smf(data):
    """Mirror of Music.kt MidiParser subset; returns events/duration."""
    assert data[:4] == b"MThd"
    hlen, fmt, ntrk, div = struct.unpack_from(">IHHH", data, 4)
    check(fmt in (0, 1), f"SMF format {fmt} in engine subset")
    check(div & 0x8000 == 0 and div > 0, f"SMF division {div} (not SMPTE)")
    pos, tempos, raw = 8 + hlen, [(0, 500_000)], []
    for _ in range(ntrk):
        check(data[pos:pos + 4] == b"MTrk", "MTrk chunk")
        (tlen,) = struct.unpack_from(">I", data, pos + 4)
        p, end, tick, running = pos + 8, pos + 8 + tlen, 0, -1
        pos = end
        def vlq(p):
            v = 0
            while True:
                b = data[p]; p += 1
                v = (v << 7) | (b & 0x7F)
                if not b & 0x80:
                    return v, p
        while p < end:
            delta, p = vlq(p); tick += delta
            if p >= end: break
            status = data[p]
            if status < 0x80:
                check(running >= 0, "running status has prior status")
                status = running
            else:
                p += 1
                if status < 0xF0: running = status
            if status == 0xFF:
                mtype = data[p]; p += 1
                mlen, p = vlq(p)
                if mtype == 0x51 and mlen == 3:
                    tempos.append((tick, int.from_bytes(data[p:p + 3], "big")))
                p += mlen
            elif status in (0xF0, 0xF7):
                mlen, p = vlq(p); p += mlen
            elif 0x80 <= status <= 0xEF:
                kind, ch0 = status & 0xF0, status & 0xF
                ch = 15 if ch0 == 9 else ch0
                d1 = data[p] & 0x7F; p += 1
                d2 = 0
                if kind not in (0xC0, 0xD0):
                    d2 = data[p] & 0x7F; p += 1
                raw.append((tick, kind, ch, d1, d2))
            else:
                check(False, f"SMF status {status:#x} in engine subset")
    def seconds(tick):
        sec, last_t, us = 0.0, 0, 500_000
        for tt, uu in sorted(tempos, key=lambda e: e[0]):  # stable, mirrors Music.kt sortedBy
            if tt > tick: break
            sec += (tt - last_t) / div * us / 1e6; last_t, us = tt, uu
        return sec + (tick - last_t) / div * us / 1e6
    return div, tempos, raw, seconds

for name, m in manifest["music"].items():
    data = lumps[name]
    check(hashlib.sha256(data).hexdigest() == m["sha256"], f"{name} lump == manifest sha256")
    mid = (ROOT / "out" / f"{name.lower()}.mid").read_bytes()
    check(mid == data, f"{name} .mid export == lump bytes")
    div, tempos, raw, seconds = parse_smf(data)
    check(div == m["ppq"], f"{name} ppq {div}")
    bpm = round(60_000_000 / sorted(tempos, key=lambda e: e[0])[-1][1])
    check(bpm == m["bpm"], f"{name} tempo {bpm} bpm")
    ons = [(t, c, n, v) for t, k, c, n, v in raw if k == 0x90 and v > 0]
    offs = [(t, c, n) for t, k, c, n, v in raw if k == 0x80 or (k == 0x90 and v == 0)]
    check(len(ons) == len(offs), f"{name} note on/off paired {len(ons)}/{len(offs)}")
    # FIFO pairing per (channel, note): every on matched by later off
    open_notes = {}
    paired = True
    for t, k, c, n, v in sorted(raw):
        if k == 0x90 and v > 0:
            open_notes.setdefault((c, n), []).append(t)
        elif k == 0x80 or (k == 0x90 and v == 0):
            if not open_notes.get((c, n)):
                paired = False
            else:
                open_notes[(c, n)].pop(0)
    check(paired and not any(open_notes.values()), f"{name} FIFO pairing, none hanging")
    check(all(0 <= n <= 127 and 1 <= v <= 127 for _t, _c, n, v in ons),
          f"{name} note/velocity ranges")
    max_tick = max(t for t, _k, _c, _n, _v in raw)
    check(max_tick <= m["loop_ticks"], f"{name} last event tick {max_tick} <= loop {m['loop_ticks']}")
    check(abs(seconds(m["loop_ticks"]) - m["duration_seconds"]) < 0.01,
          f"{name} loop duration {m['duration_seconds']}s")
    progs = {c: n for _t, k, c, n, _v in raw if k == 0xC0}
    check(progs == {int(c): p for c, p in m["programs"].items()},
          f"{name} programs {progs}")
    chans = sorted({c for _t, c, _n, _v in ons})
    check(all(c in (0, 1, 2, 15) for c in chans), f"{name} channels {chans} (9->15 percussion)")
    if m["tier"] in ("hard", "boss"):
        check(15 in chans, f"{name} percussion present")
    # loop closure: final-bar bass root == first-bar bass root (tonic)
    bass = sorted((t, n) for t, c, n, _v in ons if c == 1)
    check(bass[0][1] == bass[-1][1] or bass[-1][1] - bass[0][1] == 12,
          f"{name} loop tonic closure bass {bass[0][1]}->{bass[-1][1]}")
    counts = {}
    for _t, c, _n, _v in ons:
        counts[c] = counts.get(c, 0) + 1
    expect = {15 if int(c) == 9 else int(c): n for c, n in m["notes_per_channel"].items()}
    check(counts == expect, f"{name} notes/channel {counts}")

print("\n".join(notes))
print(f"\n{len(notes)} pass, {len(fails)} fail")
if fails:
    print("\n".join(fails)); sys.exit(1)
