# Consolidated Report — UltraDooM WAD Teardown Swarm

2026-12-16. Four lanes parallel + consolidation. **No git push this run**
(PR #13 race avoidance) — deliverables local under
`~/workspace/ultradoom-wad-teardown/`, ready to push on Glenn's go.
Main clone, D5 isolated clones, seam prototype untouched. No execution-risk
flag tripped in any lane. Verified: zero `.wad/.mus/.mp3/.ogg/.pdf` (and no
`.wav`) in deliverables.

## Per-lane verdicts

### Lane 1 — Census: COMPLETE [verified Freedoom; official pending]
- `census/census.py` (14,599 B) stdlib-only, aggregate-only output
  (coordinates/angles/tags never emitted), reusable on Glenn's laptop.
- Freedoom 0.13.0 run: Phase 1, 36 maps — 14,556 sectors, 88,016 linedefs,
  183 secrets, hard monsters 6,355 / 588,150 HP; Phase 2, 32 maps — 10,323
  sectors, 76,040 linedefs, 142 secrets, hard 4,347 / 698,610 HP. Hard HP
  per placed health point 33.8 (P1) vs 38.3 (P2). Biggest E4M7 / MAP12;
  HP peak MAP11 51,460.
- `OFFICIAL-196-SKELETON.csv` (100,327 B): 196 maps locked order, 4,704
  stat cells `pending-inventory`. **Official WADs not on VM** [verified
  bounded find] — no official stat invented.
- Flags: exit special 124 documented vanilla but missing from encyclopedia
  ch04 §9; UDMF/Hexen maps flagged not parsed (check ID1.WAD on Glenn's run);
  placed economy excludes drops/skill doubling.

### Lane 2 — Grammar: COMPLETE [verified structure; tuning assumed]
- `grammar/LEVEL-DESIGN-GRAMMAR.md` (51,990 B, 813 lines): per-episode
  teardown E1→Legacy, 39 testable rules (CT-01…13 connective tissue,
  OL-01…14 original levels extending UD01, DW-01…12 director-kept),
  18 anti-patterns incl. BFG-parade failure + 8 softlock risks.
- Census summary didn't exist at lane check → per-map quantities labelled
  pending-census with §5 contract table (claim → census field → rule retuned).

### Lane 3 — Seam atlas: COMPLETE [assumed/pending; 0 verified rows]
- `seams/SEAM-ATLAS.csv` (52,617 B, 195 rows = 174 sequential + 21 Master)
  + `SEAM-ATLAS.md` (17,424 B) + generator script.
- Verdicts: physical candidate 25 (E1 techbase 6 @80, Doom II city 9 @75,
  TNT Io-labs 10 @76), virtual 154, pending 16 (SIGIL II/Legacy). Hard-fail
  61 rows; all 11 chapter boundaries virtual/intermission. Threshold
  proposed 70/100 (sensitivity 60→84, 65→52, 70→25, 75→25, 80→6 physical).
- Master entrances: built-on-wing 9, secret-exit 7, dual-door 4, nested 1
  (Bad Dream). Locked 14 Dec scatter reconciled, **zero deviations**.
- Evidence: assumed 148, pending-inventory 47, verified 0 — scores are
  theme/size-class estimates, not measurements, until TD-01 census.

### Lane 4 — Audio: COMPLETE [verified Freedoom; official skeleton]
- `audio/AUDIO-INVENTORY.md` (27,309 B) + `audio-lumps-freedoom.csv`
  (14,490 B, 432 lumps, names/sizes only, no payload extracted).
- Freedoom1: music D_* 41, SFX DS* 69; freedoom2: music 35, SFX 109
  (69 + 40 Doom-II additions). GENMIDI arithmetic checks (11,908 B).
  MUS-vs-MIDI per lump not asserted (some exceed 64 KiB MUS ceiling) —
  bake must sniff.
- Official catalog skeleton only; 6 encyclopedia-documented names labelled
  documented-convention, rest pattern + pending-inventory. Dynamic deck map
  for all 30 Operations, −1.5 dBTP at final bus, bake manifest spec.

### Lane 5 — Consolidation: COMPLETE
- `OPERATIONS-MASTER-PLAN.md`: 30 Operations v2 splits (196/30 = 6.53 avg,
  sizes 4–8 honestly vs 5–7 band), bridges, arsenal carry + toll, corpse-drop,
  director waves/Hell Escalates, Master four seam types vs lock, work orders
  TD-01…10 sequenced with acceptance criteria, Glenn calls §8.

## Verified vs pending Glenn inventory

Verified now: Freedoom census + audio census, 196-map structure/order,
seam arithmetic + locked-placement reconciliation, grammar structure.
Assumed: all official seam scores, tuning numbers, economy ratios, timers.
Pending Glenn's laptop run (TD-01): every official per-map stat, official
audio catalog, Hodges set, wad hashes. Next step is Glenn's: copy
`census/census.py`, run `census/README.md` commands in WSL2, send back
CSV/JSON + `wad-inventory.txt` — WADs never travel.

## Glenn calls (consolidated, deduplicated)

1. 30 Ops at 4–8 vs strict 5–7 (32) vs 35–37 finales-everywhere.
2. Master dual-door keep/fold; nested alternate entrances ×3 vs Bad Dream unique.
3. Seam threshold 70 hold vs change; tram vs intermission; Master return rows.
4. Corpse timer, lives/tokens, Master-branch death scope.
5. BFG cores; toll exact %.
6. Arcade vs Continuous naming; director in Power Fantasy.
7. Hodges source set; default deck per mode; mashup vs crossfade.
8. First original chapter theme; feel targets (mission length, secret density).
9. Fill SIGIL II/Legacy seam scores assumed now vs wait for census.
10. License + CI (unchanged merge blockers, not plan blockers).

## Files

See INDEX.md for full tree with paths. All under
`~/workspace/ultradoom-wad-teardown/` (INDEX, CONSOLIDATED-REPORT,
OPERATIONS-MASTER-PLAN, census/, grammar/, seams/, audio/).
Ready to push to PR #13 on Glenn's go; not pushed this run.

## Verified update — DOOM.WAD census (16 Dec 2026)

Ultimate v1.9ud verified by size+MD5+SHA-256; 36 maps, 5,616 sectors,
32,114 linedefs, 165 secrets, hard 3,245 monsters/397,200 HP. Op1:
894 sectors, 30 secrets, hard 558 monsters/29,570 HP, health 2,464.
E1 seam re-score: verdicts unchanged (physical 81–87; secret/chapter
virtual by hard-fail), limits over-penalized in assumed atlas. E4 music
reuses E1 lumps (no D_E4M*). Detail: `op1/OP1-CENSUS.md`.
