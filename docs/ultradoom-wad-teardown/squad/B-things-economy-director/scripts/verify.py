#!/usr/bin/env python3
"""Verify Team B deliverables: boundaries, reconciliation, forbidden scan.

Fails (exit 1) on: forbidden file types, binary payloads, coordinate-like
CSV columns, lump-payload markers, broken row counts or sum mismatches,
source WAD hash/permission drift. Aggregate data only -- see README.
"""
import csv, hashlib, os, re, sys
ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
DATA = os.path.join(ROOT, "data")
WAD = os.path.expanduser("~/workspace/wad-vault-local/DOOM.WAD")
FORBIDDEN_EXT = {".wad",".mus",".mid",".mp3",".ogg",".wav",".pdf",".png",
                 ".jpg",".lmp",".bin",".zip"}
FORBIDDEN_COL = re.compile(r"(^|_)(x|y|angle|vertex|vertices|coord|coords|"
                           r"position_x|position_y|tag)($|_)")
# note: op_position/campaign_index are sequence numbers, allowed explicitly
ALLOWED_COL = {"op_position", "campaign_index"}
errors, notes = [], []

for dirpath, _, files in os.walk(ROOT):
    for fn in files:
        path = os.path.join(dirpath, fn)
        ext = os.path.splitext(fn)[1].lower()
        if ext in FORBIDDEN_EXT:
            errors.append(f"forbidden file type: {path}")
        raw = open(path, "rb").read()
        if b"\x00" in raw:
            errors.append(f"binary/NUL payload: {path}")
        notes.append(f"{os.path.relpath(path, ROOT)}\t{len(raw)} B")

def rows(name):
    with open(os.path.join(DATA, name), newline="") as f:
        r = list(csv.DictReader(f))
    for col in r[0].keys() if r else []:
        if col not in ALLOWED_COL and FORBIDDEN_COL.search(col):
            errors.append(f"coordinate-like column {col} in {name}")
    return r

census = rows("01-thing-census-by-type-skill.csv")
maps = rows("02-map-economy.csv")
curves = rows("03-episode-op-curves.csv")
comp = rows("04-monster-composition.csv")
arc = rows("05-weapon-ammo-health-arc.csv")
budgets = rows("06-director-budgets-op1.csv")
anchors = rows("07-anchor-criteria-op1.csv")
scaling = rows("06b-director-budget-scaling-op1-op5.csv")
elites = rows("08-elite-plan-op1.csv")
corpse = rows("09-corpse-drop-tuning.csv")
totals = rows("10-thing-type-totals.csv")

expect = {"maps": (len(maps), 36), "arc": (len(arc), 36),
          "budgets": (len(budgets), 6), "anchors": (len(anchors), 23),
          "scaling": (len(scaling), 34), "corpse": (len(corpse), 34)}
for k, (got, want) in expect.items():
    if got != want: errors.append(f"{k}: {got} rows != {want}")
if len({r['map'] for r in maps}) != 36: errors.append("map set != 36 unique")
if {r['map'] for r in budgets} != {"E1M1","E1M2","E1M3","E1M9","E1M4","E1M5"}:
    errors.append("Op1 budget map set wrong")

# reconciliation: 01 -> 10, 02 -> ALL36 curve, 04 -> 02 hard HP
for t in totals:
    sel = [r for r in census if r["thing_type"] == t["thing_type"]]
    for k in ("easy","medium","hard","mp_only","total_records"):
        if sum(int(r[k]) for r in sel) != int(t[k]):
            errors.append(f"type {t['thing_type']} {k} mismatch 01 vs 10")
all36 = [r for r in curves if r["scope"] == "ALL36"][0]
for k in ("monsters_hard","monster_hp_hard","secrets","sectors","linedefs"):
    if sum(int(r[k]) for r in maps) != int(all36[k]):
        errors.append(f"ALL36 {k} mismatch")
for m in maps:
    hp = sum(int(r["hp_total"]) for r in comp
             if r["map"] == m["map"] and r["skill"] == "hard")
    if hp != int(m["monster_hp_hard"]):
        errors.append(f"{m['map']} composition HP {hp} != {m['monster_hp_hard']}")
    if int(m["budget_pts_lean"]) if "budget_pts_lean" in m else False:
        pass
for b in budgets:
    if int(b["budget_pts_lean"]) != 0: errors.append("lean budget != 0")
    if not (int(b["budget_pts_expected"]) <= int(b["budget_pts_heavy"])
            <= int(b["budget_pts_arsenal"])):
        errors.append(f"{b['map']} budget order broken")
    if int(b["director_hitscan_cap"]) * 3 > int(b["director_alive_cap"]) + 2:
        errors.append(f"{b['map']} hitscan cap > ~1/3 alive")

# source WAD untouched, still private
raw = open(WAD, "rb").read()
if hashlib.sha256(raw).hexdigest() != \
   "6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f":
    errors.append("source WAD sha256 drift")
if (os.stat(WAD).st_mode & 0o777) != 0o600:
    errors.append("source WAD mode != 600")

print("\n".join(sorted(notes)))
print(f"\nrows: census={len(census)} maps={len(maps)} comp={len(comp)} "
      f"types={len(totals)} anchors={len(anchors)} elites={len(elites)}")
if errors:
    print("FAIL:"); [print(" -", e) for e in errors]; sys.exit(1)
print("VERIFY OK: no forbidden files/payloads/columns; sums reconcile; "
      "WAD hash+600 intact")
