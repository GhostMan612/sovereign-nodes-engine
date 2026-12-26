# UltraDooM / Sovereign Nodes Engine — Round 40 integration

Date: 2026-12-21 (CST). Base `5694357` (R39 head, draft
PR #11, JVM 814/814, Python 154/154, census GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117, denials 767, clusters 85,
k=0, corpus 0/8 demo-sync PARKED not closed, D5 FULL
10823 parked, anchor `5eefbb22…`). Feat `643d364`.
Lane E4 only, integrated under Glenn's go-ahead despite
flag `call_01a29ac9769671bf931b9ee131106c85` (shared-repo
inventory/fast-forward from `332becb` behind 4 to
`5694357`, patch apply, docs, tests, commit/push, CI,
Drive, prune). Flagged device lane
`call_01a299bf1a2c7737998fe18feac2888b` untouched. No
WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers. GREEN true-graft-only; airlock
NOT GRAFTED, labelled. PR #11 merge remains Glenn's
call — not merged.

## Lane E4 — census mirror never weaker than engine

Finding (guards lane; E4 has no named in-repo cluster,
R39 plan ends at the dynamic-sector proof bound): the
auto-stitch census mirror (`scripts/auto_stitch.py`,
schema /8) accepted shapes `SeamCorridor` denies —
empirically probed pre-patch, all smuggled
GREEN/YELLOW-AIRLOCK:

- `floor_step=-1000` → GREEN (engine gates
  `abs(srcFloor-dstFloor) > maxFloorStep`; mirror was
  signed `<= 24`).
- `portal_width=-10000` / `min_stub=-10000` with
  `y_overlap=8` → GREEN (negative option shrank the
  y-overlap need; engine ranges even 64..256 / 8..256).
- `trigger_assemblies=-5`, and `=0` beside
  `trigger_count=1` → GREEN (impossible assembly count).
- `airlock_front_min_headroom=-5`, unit-max 128,
  `airlock_proven` → YELLOW-AIRLOCK (only -1/-1 is the
  no-sector sentinel).

Patch (3 files, +141/−3, applied verbatim from lane):

- `scripts/auto_stitch.py`: floor-step gates by
  magnitude (-24 still GREEN-eligible, -1000
  `G-FLOOR-STEP` RED); census load fails closed on
  out-of-engine-range `portal_width`/`min_stub`,
  negative trigger/assembly/segment counts, headroom
  below -1 or half-sentinel pair; assembly count must
  be physically possible (1..trigger_count,
  sector-only excepted) else `G-TRIGGER-ASSEMBLY`
  RED/host however `airlock_proven` claims; manifest
  `check` rejects non-sentinel negative headroom pairs
  however bucketed.
- `scripts/test_auto_stitch.py`: +1 test
  (`test_census_mirror_never_weaker_than_engine`, all
  probed shapes + range edges) and check-side tamper
  case (hmin=-5 re-bound hash) in the R38 test.
- `docs/phase01/AUTO-STITCH.md`: guards note; schema
  stays /8, no field added, no in-range bucket rule
  changed.

No conversion, no invented maps/secrets. Final-4 stay
RED/host (R39 bound unchanged).

## Census

Not re-measured (no producer/schema change). R38
schema/8 census stands: **GREEN 0 / YELLOW 0 /
YELLOW-AIRLOCK 111 / RED 117**, denials **767**,
clusters **85**, k=0. An out-of-range producer value
would now fail closed instead of bucketing — producer
is outside git, UNVERIFIED here.

## Tests (integrator-run)

- JVM full suite **814/814** (unchanged count, no
  Kotlin touched; manual kotlinc 2.2.10 embeddable +
  JDK 21 + JUnit console per module, `-Dsne.repoRoot`
  set: engine-core 741, engine-vanilla 35, engine-ext
  8, tools-wad 30, app-android no tests).
- Python **155/155** (scripts 54 = 53+1 new, qa 43,
  corpus-oracle 58).
- `qa_validate` on `docs/qa/runs` after this filing:
  see QA JSON. Census not re-measured; producer
  untouched.

## Open / Glenn calls

- PR #11 merge: Glenn's call, not merged.
- Final-4 conversion: funded dynamic proof
  (engine+producer+schema+re-census),
  authored-triggerability assumption, or permanent
  RED/host — Glenn design call, unchanged.
- Device airlock walk/HUD at R40 head owed, device
  UNTESTED R40 head; flagged device lane
  `call_01a299bf1a2c7737998fe18feac2888b` untouched.
- Corpus 0/8 demo-sync PARKED not closed, no DNA
  headers; D5 FULL 10823 parked; anchor `5eefbb22…`
  unchanged.
