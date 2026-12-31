# D5 Round 16 — Bbox Footprint for Monsters/Things, WAKE Judged (14 Dec 2026)

Glenn authorized 14 Dec 2026 22:45 CST: "Continue D5 round 16
next." Clean-room documentation/black-box only; no Doom/Boom/
MBF/OPL source consulted. Freedoom 0.13.0 workspace-only,
SHA-256 verified (`freedoom1 7323bcc1…`, `freedoom2
a8772e08…`); no WAD/demo data committed.

Baseline reproduced before edits: ladder identical to round 15
final; FULL deaths 739/253/1659/604/922/1817/473/510,
eight-death total 6977; PLAYER_ONLY sectors 198, stuck 1004;
WAKE first-contact 138/100/66/111/369/259/457/365, WAKE kills
total 45; E1M1 `5eefbb22…` tic 1244 HP 100. One variable per
ladder run, falsification rule throughout, judged on WAKE
metrics (first-contact/kills/sectors/stuck/items), not death tic.

## 1. Entity destination footprint — kept, FULL identical

`bboxFloorCeil` generalized to any radius; `tryMoveEntity`
destination height/step checks now use the highest floor /
lowest ceiling under the entity's whole square footprint
(opening form: sectors behind impassable, monster-blocking, or
too-low openings do not support the footprint), instead of the
center sector only. Same documented square thing shape as the
round 15 player fix.

FULL deaths and kills **identical on all 8** (eight-death
6977); PLAYER_ONLY identical. WAKE first-contact identical on
all 8; only MAP10 WAKE changed (kills 10→5, sectors 31→28,
stuck 125→164, items 6→12) — monsters now refuse destinations
whose footprint step/headroom fails even when the center sector
passes. Kept on documented shape with no FULL regression.

## 2. Chase settle on footprint floor — reverted (mixed WAKE)

Non-flying chase settle `z = footprint floor` instead of
center-sector floor (unconditional and moved-only forms gave
identical ladders; opening-form filter also identical): WAKE
kills **45 → 57** and first-contact earlier on MAP10
(259→190) and MAP22 (457→374), but WAKE sectors 166→159,
stuck 1481→2468, items 86→80, and FULL eight-death collapsed
**6977 → 4334** (E1M6 739→445, E3M9 1659→461, MAP10
1817→464; FULL kills 52→71). Monsters standing on ledge-edge
footprint floors reach and attack far more; whether that is
vanilla step-up shape or our chase/attack model amplifying it
cannot be separated on this corpus, and the WAKE signal is
mixed, not overwhelming. **Reverted** per falsification rule;
center-sector chase settle stands, experiment recorded in code.

## 3. Momentum support footprint floor — kept, neutral

`applyThingMomentum` non-flying support uses footprint floor
(opening form): ladder **identical** to the entity-destination
run on all 32 rungs. Kept on documented shape (knocked/dropped
things rest on the ledge their bbox stands on).

## 4. Flying bounds footprint — kept, FULL deaths identical

Flying want/ceiling/coerce bounds from footprint floor/ceiling
(opening form): FULL deaths and kills identical on all 8;
WAKE first-contact identical, WAKE kills total unchanged
(E2M4 5→6, MAP22 6→5), sectors/stuck/items shuffled. Kept on
documented shape.

## 5. Charge bounce footprint — kept, identical

Lost-soul charge floor/ceiling bounce on footprint bounds:
ladder **identical** to the flying run. Kept on documented
shape; no demo exercises a ledge-edge bounce before death.

## Verification

- Suite **187/187** (186 + 1 new D5r16 momentum-footprint
  test), manual kotlinc + JUnit Platform Console, TMPDIR in
  workspace. Gradle test remains laptop/CI leg.
- **E1M1 hash unchanged** `5eefbb22…` tic 1244, HP 100,
  kills 5/17, levelComplete, replay match.
- Final ladder: FULL deaths 739/253/1659/604/922/1817/473/510,
  eight-death **6977** (identical to baseline); WAKE
  first-contact identical all 8, WAKE kills 45→40,
  PLAYER_ONLY identical (sectors 198, stuck 1004). Report this
  file; QA `docs/qa/runs/2026-12-14_d5round16.json`; constant
  audit updated. No WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Entity footprint destination/
momentum/flying/charge bounds are now the documented shape and
corpus-neutral on FULL; the one footprint change that moved
the corpus materially — chase settle — moved it the wrong way
on aggregate with a mixed WAKE signal and was reverted. That
asymmetry (player footprint settle was the round 15 win,
monster footprint settle is a collapse) points at the monster
chase/attack stack interacting with elevated z, or at a
settle form distinction (gravity fall to footprint floor vs
instant step-up) the corpus cannot yet separate.

Next impact order: monster z gravity/step-up form (fall to
footprint floor over tics, step-up only on crossing) judged
WAKE; blood/active draws only with documented probability
evidence; spawn-draw form only with new documentation;
steering bend rate needs a corpus that survives to a revenant
shot.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
