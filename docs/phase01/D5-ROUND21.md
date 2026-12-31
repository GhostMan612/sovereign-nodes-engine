# D5 Round 21 — Bbox Support Form (15 Dec 2026)

Glenn authorized 15 Dec 2026 08:05 CST "Continue D5 round 21:
box support form" (the preceding pause tap was accidental;
license remains undecided). Single-builder. Clean-room
documentation/black-box only; no Doom/Boom/MBF/OPL source
consulted. Freedoom 0.13.0 workspace-only, SHA-256 verified
(`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no WAD/demo
data committed.

Baseline reproduced identical to round 20 final on all 32
rungs before edits: FULL deaths 739/253/1659/604/922/1817/
473/510, eight-death total 6977; WAKE kills 40 / sectors 163 /
stuck 1490 / items 95, contact 138/100/66/111/369/259/457/365;
PLAYER_ONLY sectors 198, stuck 1004, items 70; E1M1
`5eefbb22…` tic 1244 HP 100. One variable per ladder run,
falsification rule throughout (mixed judging metrics revert
even if FULL rises), judged on PLAYER_ONLY for player forms
and WAKE for entity forms, not death tic.

## Why

Round 15's bbox footprint floor/ceiling (highest floor /
lowest ceiling among center sector and both sides of
two-sided lines intersecting the square bbox) was the largest
gain of any round, but which lines/sectors count toward
support was never isolated: the player form counted every
intersecting two-sided line, the entity form (round 16)
excluded sectors behind impassable, monster-blocking, or
too-low openings. Round 18 showed footprint-elevated z
amplifies through the step gate, so an overestimating support
form is a live suspect.

## Experiments

1. **Player opening form — kept, ladder-identical.** Player
   support adopts the entity opening gate: a sector behind an
   impassable or too-low (< player height) opening does not
   support the footprint (monster-blocking not applied to the
   player). All 32 rungs identical to baseline.
2. **Center-only ceiling — reverted.** Footprint floor kept,
   ceiling from center sector only. PLAYER_ONLY and FULL
   identical, but WAKE sectors 163→149, kills 40→38, items
   95→85, stuck 1490→3874 (MAP10 WAKE path collapse).
   Footprint ceiling stands.
3. **Support shrink 1u — reverted, mixed.** Support lines
   must intersect a bbox shrunk by 1 unit (edge-touching /
   corner-clipping lines no longer support). PLAYER_ONLY
   sectors 198→220, items 70→72, but stuck 1004→1170; WAKE
   sectors 163→179, kills 40→47, stuck 1490→1448, contact
   identical, but items 95→88; FULL 6977→5786. Mixed on both
   judges. **Reverted.**
4. **Support shrink 0.5u — reverted, mixed.** PLAYER_ONLY
   sectors 198→186, stuck 1004→935, items 70→65; WAKE kills
   40→47, sectors 163, stuck 1490→1519, items 95→90; FULL
   6977→6292. The shrink direction trades sectors against
   stuck/items at both scales; no clean form. **Reverted.**
5. **Entity blockMonsters exclusion removed — kept,
   ladder-identical.** A sector behind a monster-blocking
   line now supports the entity footprint. All 32 rungs
   identical.
6. **Entity impassable exclusion removed — kept,
   ladder-identical.** Support gate is opening height only,
   unified player/entity; impassable and monster-blocking
   flags are movement restrictions, not support removal.
   Only the diagnostic zshadow step-gate counter moved
   (E3M9 FULL 8975→5666); every hash identical.

Kept form: `bboxFloorCeil` counts both sides of every
two-sided line intersecting the square bbox whose opening
height fits the entity/player; no flag exclusions. New test
`D5r21 too-low opening sector does not support player`;
experiment record in the `bboxFloorCeil` doc comment;
constant audit and clean-room source log updated.

## Verification

- Suite **191/191** (190 + 1 new D5r21 test; core 144,
  vanilla 34, ext 8, tools 5), manual kotlinc + JUnit
  Platform Console, TMPDIR in workspace. Gradle test remains
  laptop/CI leg.
- **E1M1 hash unchanged** `5eefbb22…` tic 1244, HP 100,
  kills 5/17, levelComplete, replay match.
- Final ladder identical to baseline all 32 rungs (modulo
  the zshadow counter above): FULL deaths
  739/253/1659/604/922/1817/473/510, eight-death **6977**;
  WAKE/PLAYER_ONLY identical. Report this file; QA
  `docs/qa/runs/2026-12-15_d5round21.json`. No
  WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 21 unified the support
form on opening height and falsified the ceiling/shrink
variants, but the corpus is exactly where round 20 left it;
support-form overestimation is not the remaining desync in
the tested forms. The 1u-shrink PLAYER_ONLY sector gain
(198→220) is recorded as a signal, not kept: it was mixed
on stuck/items and FULL collapsed.

Next impact order: spawn-draw form only with new
documentation; steering bend rate needs a corpus that
survives to a revenant shot; chase-call cadence / draw
placement variants remain bracketed by rounds 19–20.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
