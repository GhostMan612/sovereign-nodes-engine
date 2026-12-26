#!/usr/bin/env python3
"""Independent validator for out/svul-sample.wad (does not import generator).
Checks: WAD directory, 8-char uppercase names, PLAYPAL/COLORMAP sizes,
PNAMES/TEXTURE1 refs resolve, picture post walk, flat=4096, sprite
offsets/feet anchor, reserved index 248/255 ban, coverage, manifest hashes.
Exit 0 = all pass."""
import hashlib, json, struct, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
wad = (ROOT / "out/svul-sample.wad").read_bytes()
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
    raw = wad[dir_off + 16 * i + 8: dir_off + 16 * i + 16]
    name = raw.split(b"\x00")[0].decode("ascii")
    check(name == name.upper() and 1 <= len(name) <= 8
          and all(c in "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-" for c in name),
          f"name law {name}")
    check(off + size <= dir_off, f"{name} inside body")
    lumps[name], _ = wad[off:off + size], order.append(name)

check(len(lumps["PLAYPAL"]) == 14 * 256 * 3, "PLAYPAL 14x256 RGB")
check(len(lumps["COLORMAP"]) == 34 * 256, "COLORMAP 34x256")
check(hashlib.sha256(wad).hexdigest() == manifest["wad_sha256"], "manifest wad sha256")
check(order == manifest["lump_order"], "manifest lump order")
for marker in ("P_START", "P_END", "F_START", "F_END", "S_START", "S_END"):
    check(marker in lumps and len(lumps[marker]) == 0, f"marker {marker}")

(pc,) = struct.unpack_from("<i", lumps["PNAMES"], 0)
pnames = [lumps["PNAMES"][4 + 8 * i:12 + 8 * i].split(b"\x00")[0].decode() for i in range(pc)]
check(all(p in lumps for p in pnames), f"all {pc} PNAMES resolve in-file: {pnames}")

def walk_picture(name):
    data = lumps[name]
    w, h, left, top = struct.unpack_from("<hhhh", data, 0)
    opaque, used = 0, set()
    for x in range(w):
        (off,) = struct.unpack_from("<I", data, 8 + 4 * x)
        p, posts = off, 0
        while data[p] != 0xFF:
            td, ln = data[p], data[p + 1]
            check(td + ln <= h, f"{name} col{x} post within height")
            used.update(data[p + 3:p + 3 + ln]); opaque += ln
            p += 4 + ln; posts += 1
            if posts > h + 2:
                check(False, f"{name} col{x} post-count guard"); break
    return w, h, left, top, opaque, used

for name in pnames:
    w, h, lo, to, opaque, used = walk_picture(name)
    check(248 not in used and 255 not in used, f"{name} {w}x{h} no reserved index, cov={opaque/(w*h):.3f}")

for name in ("SVULA0", "SVULB0"):
    w, h, lo, to, opaque, used = walk_picture(name)
    check((lo, to) == (w // 2, h), f"{name} feet-anchor offsets {lo}/{to} == centre/height")
    check(h <= 254, f"{name} height <=254 (tall-post safe)")
    check(248 not in used, f"{name} no index 248")

check(len(lumps["SVULFL01"]) == 4096, "SVULFL01 flat exactly 4096 B")
check(248 not in lumps["SVULFL01"] and 255 not in lumps["SVULFL01"], "flat no reserved index")

data = lumps["TEXTURE1"]
(tc,) = struct.unpack_from("<i", data, 0)
for i in range(tc):
    (off,) = struct.unpack_from("<i", data, 4 + 4 * i)
    tname = data[off:off + 8].split(b"\x00")[0].decode()
    masked, w, h, _cd, npatch = struct.unpack_from("<ihhih", data, off + 8)
    check(masked == 0 and 1 <= w <= 4096 and 1 <= h <= 4096, f"{tname} {w}x{h} masked=0")
    for j in range(npatch):
        ox, oy, pi, sd, cm = struct.unpack_from("<hhhhh", data, off + 22 + 10 * j)
        check(0 <= pi < pc, f"{tname} patch{j} -> {pnames[pi]} @({ox},{oy}) resolves")

for name, ok in manifest["roundtrip_exact"].items():
    check(ok is True, f"round-trip exact {name}")
for name, a in manifest["assets"].items():
    check(not a.get("uses_248") and not a.get("uses_255"), f"manifest {name} reserved-index clean")

print("\n".join(notes))
print(f"\n{len(notes)} pass, {len(fails)} fail")
if fails:
    print("\n".join(fails)); sys.exit(1)
