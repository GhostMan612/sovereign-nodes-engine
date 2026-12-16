#!/usr/bin/env python3
"""Verify Team D deliverable: bytes, forbidden payloads, CSV reconciliation.

Fails (exit 1) on: image/WAD/archive files or magic bytes anywhere in this
folder, unparseable CSV/JSON, or totals that do not reconcile across files
and against the existing census (../../census/census-doom.csv).
"""
import csv, json, sys
from pathlib import Path

HERE = Path(__file__).parent
FORBIDDEN_EXT = {".png", ".wad", ".jpg", ".jpeg", ".gif", ".bmp", ".zip",
                 ".lmp", ".bin", ".raw", ".pcx", ".tga"}
MAGICS = [b"\x89PNG", b"IWAD", b"PWAD", b"\xff\xd8\xff", b"GIF8", b"PK\x03\x04"]
errors, total = [], 0
for p in sorted(HERE.rglob("*")):
    if not p.is_file():
        continue
    total += p.stat().st_size
    print(f"{p.stat().st_size:>9}  {p.relative_to(HERE)}")
    if p.suffix.lower() in FORBIDDEN_EXT:
        errors.append(f"forbidden extension: {p.name}")
    head = p.read_bytes()[:8]
    if any(head.startswith(m) for m in MAGICS):
        errors.append(f"forbidden magic bytes: {p.name}")
print(f"{total:>9}  TOTAL")

def rows(name):
    with open(HERE / name, newline="") as f:
        return list(csv.DictReader(f))

summary = json.loads((HERE / "summary.json").read_text())
checks = [
    ("lump-census rows == numlumps",
     len(rows("lump-census.csv")) == summary["numlumps"]),
    ("textures rows == defined",
     len(rows("textures.csv")) == summary["textures_defined"]),
    ("flats rows == defined",
     len(rows("flats.csv")) == summary["flats_defined"]),
    ("sprites rows == sprite lumps",
     len(rows("sprites.csv")) == summary["sprite_lumps"]),
    ("texture refs reconcile (textures.csv vs summary)",
     sum(int(r["used_refs"]) for r in rows("textures.csv"))
     == summary["texture_refs_total"]),
    ("texture refs reconcile (by-map vs summary)",
     sum(int(r["total_refs"]) for r in rows("texture-usage-by-map.csv"))
     == summary["texture_refs_total"]),
    ("flat refs reconcile (flats.csv vs summary)",
     sum(int(r["used_refs"]) for r in rows("flats.csv"))
     == summary["flat_refs_total"]),
    ("flat refs reconcile (by-map vs summary)",
     sum(int(r["total_refs"]) for r in rows("flat-usage-by-map.csv"))
     == summary["flat_refs_total"]),
    ("palette-colormap rows == 2 whole + 14 + 34",
     len(rows("palette-colormap.csv")) == 50),
    ("sky ceiling sectors reconcile",
     sum(int(r["f_sky1_ceiling_sectors"]) for r in rows("sky-by-map.csv"))
     == summary["sky_ceiling_sectors_total"]),
    ("report present", (HERE / "D-TEXTURES-SPRITES.md").exists()),
]
census_path = HERE / "../../census/census-doom.csv"
if census_path.exists():
    census = {r["map"]: r for r in csv.DictReader(open(census_path))}
    mine = {r["map"]: r for r in rows("map-usage-summary.csv")}
    checks.append(("sidedefs/sectors/things match existing census, 36 maps",
                   len(mine) == 36 and all(
                       census[m]["sidedefs"] == mine[m]["sidedefs"] and
                       census[m]["sectors"] == mine[m]["sectors"] and
                       census[m]["things"] == mine[m]["things"]
                       for m in mine)))
for label, ok in checks:
    print(("PASS " if ok else "FAIL ") + label)
    if not ok:
        errors.append(label)
if errors:
    print("VERIFY FAILED:", errors); sys.exit(1)
print("VERIFY OK: no png/wad/image/archive payloads; totals reconcile.")
