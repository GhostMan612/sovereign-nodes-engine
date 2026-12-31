# UltraDooM / Sovereign Nodes Engine — Round 53 integration

Date: 2026-12-23 (CST). Base `2a7fa55` (R52 head, draft
PR #11, JVM 856 via CI, Python 227/227, census
GREEN 0 / YELLOW-AIRLOCK 111 / RED 117, denials 767,
k=0, corpus 0/8 demo-sync PARKED not closed, D5 FULL
10823 parked). Feat `185d62f`. Glenn approved Operation 2
builder + host routing integration and the separate
engine-fixes patch attach. No WAD/built map/pictures in
git, no BYO, no workflow edits. Schema stays `/8`.
Census NOT re-measured — GREEN0/YA111/RED117 denials767
stands. PR #11 merge remains Glenn's call — not merged.
Device walk UNTESTED.

## Operation 2 merged maps builder (scripts only)

- Builder patch applied clean at `2a7fa55`, byte-identical
  to the handover (reviewer reverse-apply check):
  `build_operation.py` (per-map `tag_width`, E2M2 2000
  wide around its 1044/1323 tags; overlapping blocks
  refused), `verify_operation.py`, +6 builder tests,
  `plans/op2a.json` + `plans/op2b.json`.
- E1M6+E1M7 become E9M2, E2M1-E2M4 become E9M3, E1M8
  singleton between them, no secret exits. Each lump
  carries its own facts lump (OPSEAM2/OPSEAM3, format 2)
  and UMAPINFO blocks for all three merged maps
  (E9M1 next E9M2, E9M2 next E1M8 music D_E1M6, E9M3
  next E2M5 music D_E2M1); pack load order op2 after
  op1 makes the corrected UMAPINFO the last lump.
- Build proof outside repo from the vault IWAD, exact
  expected counts: E9M2 2345 lines / 427 sectors /
  3286 segs / 1099 nodes / blockmap 10514; E9M3 4101 /
  673 / 5700 / 1806 / blockmap 15717.
- `verify_operation.py`: `"ok": true` both, shared tags
  `{}` (30 numbers E9M2, 78 E9M3), differences `{}`.
- Operation 1 rebuilt with the changed script is
  byte-identical to the pre-patch script's output.
- Pack bakes (headless, out outside repo): E9M2
  `match=true map=E9M2 wads=2`, E9M3 `match=true
  map=E9M3 wads=2`.

## Host routing (MergedOperationHost + EngineHost)

- `MergedOperationHost` definitions pin placements:
  E9M2 sectors E1M6 0-249 / E1M7 250-419, starts
  32,-1376,90 / -1888,2416,90, entry chapter 0 map 5,
  live exit line 2162; E9M3 sectors 0-91 / 92-336 /
  337-464 / 465-669, starts 0,48,90 / 2144,-1312,270 /
  1008,-5984,180 / 800,-7040,270, entry chapter 1
  map 0, live exit line 3886.
- Facts parse fails closed on any disagreement (format,
  map, origins, sector ranges, starts, line/join
  contiguity, exit line, any secret exit or crossing);
  unregistered lump plays as a plain single map and
  boundaries fall back to stitch/single routing.
- Boundaries: E9M1 normal exit lands E1M6 and enters
  E9M2; E1M8 bridge lands E2M1 and enters E9M3 (seam
  entry and campaign entry both). Exit advance from
  final origin: 2162 E1M7->E1M8, 3886 E2M4->E2M5.
- Entry duties per origin by sector range: first entry
  clears keys, sets checkpoint, reveals origin + prior
  joins on automap; join sectors keep previous origin.
  Mid-lump E9M2/E9M3 save rebinds with entered origins
  seeded (no key wipe on load).
- Music: first origin's track through the lump
  (D_E1M6 / D_E2M1), no per-origin change.
- `Op2MergedHostTest` +6 tests.

## Four engine faults (separate patch, integrated)

Engine-fixes patch attached after builder/host landed
(Glenn yes on record), applied clean, integrated at
`7c0342c` with reviewer findings gated: specials 16/76
close, wait 30 s, reopen to lowest-neighbor-ceiling-4,
stay-open-on-player-block gated to 16/76 movers only
(snapshot moverExtra bit), monsters inert on 16/76;
teleporter lines front-side only; crusher restart
keeps its top (Boom-gated, vanilla keeps stopped
height); stairs skip already-moving sectors.
`Operation2SpecialsTest` +6, SOURCE-LOG rows. Demo
corpus traces may move on these paths — corpus stays
0/8 parked, not re-baselined here.

## Verification

- Python: scripts **130/130** (124 + 6 builder),
  tools/qa 45/45, tools/corpus-oracle 58/58 —
  total **233/233** integrator-run.
- CI on feat `185d62f`: push run 4/4 success
  (android-compile, hygiene, jvm-suite, python-tools);
  PR run jvm-suite failed on Maven Central HTTP 429
  fetching the Kotlin plugin POM (infra, not tests) —
  docs head re-runs both.
- Independent reviewer PASS, 4 low findings, none
  blocking; origins-only discrimination hardened with
  map-name check before commit. Remaining lows:
  facts line ranges not exact-pinned (same laxity as
  Op1), malformed-pack seam retry, join-sector save
  seeding (same pattern as Op1).
- QA D15: `docs/qa/runs/2026-12-23_swarm-r53.json`,
  head = feat `185d62f`.
