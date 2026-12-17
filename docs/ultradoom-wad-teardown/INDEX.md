# UltraDooM WAD Teardown + Operations Planning — Index

2026-12-16 swarm, parallel to D5 lanes F–K and virtual-seam prototype.
**Local only — not pushed to git this run** (PR #13 race avoidance); docs are
ready to push on Glenn's go. Main clone, D5 clones, seam prototype untouched.
Route B clean-room: aggregate statistics/design grammar only; no official
geometry, layouts, assets, or music copied anywhere in this folder.
Official WADs are on Glenn's laptop, **not on the VM** [verified bounded
search] — official per-map stats are pending his census run, never invented.

## Read order

1. [CONSOLIDATED-REPORT.md](CONSOLIDATED-REPORT.md) — per-lane verdicts, key
   numbers, verified vs pending, Glenn calls.
2. [OPERATIONS-MASTER-PLAN.md](OPERATIONS-MASTER-PLAN.md) — 30 Operations,
   economy, corpse-drop, director, Master peppering, work orders TD-01…10.
3. Lane docs below as needed.

## Lanes

### 1. Census — `census/`
- `census.py` — stdlib-only reusable WAD census (aggregate output only;
  coordinates/tags never emitted). Runs on Glenn's laptop against official
  WADs; see `census/README.md` for exact WSL2/PowerShell commands.
- `CENSUS-SUMMARY.md` — Freedoom Phase 1+2 verified census (68 maps).
- `census-freedoom1.csv/.json`, `census-freedoom2.csv/.json` — per-map stats.
- `OFFICIAL-196-SKELETON.csv` — 196 maps locked order, 4,704 stat cells
  `pending-inventory`, expected source WAD per map.
- `make_skeleton.py`, `make_summary.py` — regenerators.

### 2. Grammar — `grammar/`
- `LEVEL-DESIGN-GRAMMAR.md` — per-episode teardown + 39 testable rules
  (CT connective tissue, OL original levels, DW director-kept) + 18
  anti-patterns. Census-dependent claims labelled pending-census with a
  contract table mapping each to the field that settles it.

### 3. Seam atlas — `seams/`
- `SEAM-ATLAS.md` + `SEAM-ATLAS.csv` — 195 boundaries (174 sequential + 21
  Master entrances) scored /100 with hard-fail gates; 25 physical candidates,
  154 virtual, 16 pending; **0 official rows verified** until census.
- `generate_seam_atlas.py` — reproducible generator for census rerun.

### 4. Audio — `audio/`
- `AUDIO-INVENTORY.md` — Freedoom lump census (names/sizes only, no payload
  extracted), official catalog skeleton, dynamic Hodges-vs-classic deck map
  for 30 Operations, −1.5 dBTP rule, bake manifest field spec.
- `audio-lumps-freedoom.csv` — 432 lumps.

## Standing rules honored

Personal private build, baked-in, no BYO/import/SAF. Official data never in
git/public APK; personal bake laptop/private only. Director kept. Death
restarts Operation + corpse-drop, keys never drop. HD/FHD default outside
Classic/strict. Don't redesign id maps; redesign connective tissue.

## Verified update — DOOM.WAD landed (16 Dec 2026)

Glenn uploaded Ultimate Doom v1.9ud `DOOM.WAD` (12,408,292 B, MD5
`c4fe9fd9…2083`) to private Drive wad-vault; local copy
`~/workspace/wad-vault-local/` (600, never git). All 36 maps censused
(`census/census-doom.csv/.json`), skeleton DOOM.WAD rows filled, Op1
detailed report + E1 seam re-score + audio catalog + bake manifest in
[`op1/OP1-CENSUS.md`](op1/OP1-CENSUS.md). Op2 needs no new WAD (same
DOOM.WAD); next needed is SIGIL.WAD for Op6.
