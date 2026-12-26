# D5 Round 29 — Symmetric Overlap Compensating Candidates (15 Dec 2026)

Glenn authorized 15 Dec 2026 "just continue with D5".
Single-builder. Clean-room documentation/black-box only; no
Doom/Boom/MBF/OPL source consulted. Freedoom 0.13.0
workspace-only; no WAD/demo data committed. No Drive refresh
(Glenn: laptop copy already working).

Question from round 27: symmetric fixed-point player-thing
overlap (`|diff| < radiusSum<<16`, replacing asymmetric
whole-unit floor `|diff shr 16| < radiusSum`) improved
PLAYER_ONLY (sectors 198->204, stuck 1004->892, items 70)
but WAKE was mixed (kills 40->54, sectors 163->176, items
95->85, stuck 1490->2506) and FULL collapsed 6977->5228.
Round 29 pairs it with one compensating candidate at a
time, judged PLAYER_ONLY/WAKE first, FULL as falsification;
keep only non-mixed or documented forms.

Baseline reproduced identical to round 28 final before
edits: FULL deaths 739/253/1659/604/922/1817/473/510,
eight-death 6977, kills 52; PLAYER_ONLY sectors 198, stuck
1004, items 70; WEAPON kills 18; WAKE kills 40, sectors
163, stuck 1490, items 95. Symmetric alone reproduced
round 27 exactly (PLAYER_ONLY 204/892/70, WAKE
54/176/2506/85, FULL 5228).

## Paired candidates (all reverted)

Scope splits (which things get symmetric overlap):
- Entity side too (monster-monster + monster-player):
  WAKE kills 42, sectors 132, items 74, stuck 1888; FULL
  5102. Worse (matches round 27 entity-side read).
- Monsters only (decorations asymmetric): PLAYER_ONLY
  sectors 206, stuck 958, items 70; WAKE kills 55, sectors
  163, items 91, stuck 2489; FULL 5228 (death tics
  identical to symmetric-all). The PLAYER_ONLY signal is
  monster-side; WAKE stuck still falsifies.
- Decorations only (monsters asymmetric): PLAYER_ONLY
  sectors 197, stuck 969, items 67 (worse than baseline);
  WAKE kills 37, sectors 166, items 93, stuck 1393; FULL
  death tics identical to baseline, 6977, kills 51.
  Decoration symmetry alone is PLAYER_ONLY-negative and
  FULL-neutral — it is not the signal.

Pickup form:
- Pickup bbox overlap (square vs standing circle distance):
  PLAYER_ONLY identical to symmetric (204/892/70); WAKE
  kills 52, sectors 175, items 93, stuck 2264; FULL 5228.
  WAKE items recover toward baseline, stuck does not.
- Pickup whole-unit floor bbox: WAKE kills 52, sectors 175, items 93,
  stuck 2264; FULL 5228 — aggregates identical to pickup
  bbox (FULL items 90 vs 91). Same verdict.

Entity z / settle / step interaction:
- Entity vertical-overlap requirement (round 18 form) on
  top of symmetric: WAKE kills 45, sectors 170, items 88,
  stuck 1915; FULL 5215. Stuck improves vs symmetric,
  still mixed vs baseline.
- Chase settle on footprint floor (round 16 form): WAKE
  kills 74, sectors 169, items 103, stuck 1920, contact
  earlier (MAP10 259->190); FULL collapses further to
  4078. Best WAKE kills/items of the round, worst FULL —
  oracle-shaped, falsified.
- Thing-vs-line blocking order in tryMove/tryMoveEntity is
  a pure boolean AND with no side effects; reordering is
  identical by construction, not run.

Draw consumers on the new phase:
- Documented active draw (3/256 per chase step, activeSound
  things only): WAKE kills 51, sectors 201, items 77,
  stuck 2035, contact later on 5/8; FULL 4273. Mixed.
- Blood N=1 assumed draw per damaging hit, before pain
  roll: FULL eight-death 7508 (above baseline 6977; MAP10
  death 1817->3643) but WAKE kills 41, sectors 156, items
  74, stuck 3180, contact later. FULL-only gain with WAKE
  collapse is the oracle pattern the falsification rule
  exists to reject; not kept, recorded as signal only.
- Blood N=3 same placement: WAKE kills 51, sectors 162,
  items 90, stuck 1882; FULL 4199. Mixed.
- Spawn phase 0-3 (max(1, idle-(byte&3)), direct mapping):
  WAKE kills 41, sectors 161, items 89, stuck 1661; FULL
  3721. Mixed.

No pairing made WAKE non-mixed while holding the
PLAYER_ONLY gain; every FULL recovery (blood N=1) came
with WAKE collapse, and every WAKE improvement (settle,
pickup bbox, entity-z) left FULL at or below the symmetric
collapse. Symmetric overlap stays reverted; asymmetric
whole-unit floor stands. Inference labeled: either the
asymmetric form is the documented-shape truth and the
PLAYER_ONLY gain is oracle noise, or the compensating
consumer is outside this candidate set (monster chase
step geometry / direction choice remains the largest
unmodeled surface). Do not retest symmetric overlap
without a candidate outside rounds 27+29 sets.

## Verification

- Suite **193/193** (core 146, vanilla 34, ext 8,
  tools 5), manual kotlinc + JUnit Platform
  Console, TMPDIR in workspace. Gradle test remains
  laptop/CI leg. No behavior change kept: final ladder
  identical to baseline all four rungs; FULL eight-death
  6977, corpus 0/8. E1M1 anchor unchanged `5eefbb22...`.
- Report this file; QA
  `docs/qa/runs/2026-12-15_d5round29.json`; constant audit
  and clean-room source log updated. No WAD/demo/
  commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 29 exhausts the
compensating-candidate set around symmetric overlap
(scope, pickup, entity-z, settle, active, blood, spawn
phase) without a non-mixed pairing. Next impact: monster
chase step geometry/direction-choice exactness, or pause
D5 for the license decision — Glenn's call.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no
merge, no CI, main untouched).
