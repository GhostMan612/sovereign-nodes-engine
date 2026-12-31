# D5 Round 17 — Monster Z Gravity/Step-Up, WAKE Judged (14 Dec 2026)

Glenn authorized 14 Dec 2026 23:41 CST: "Continue D5 round 17
next." Clean-room documentation/black-box only; no Doom/Boom/
MBF/OPL source consulted. Freedoom 0.13.0 workspace-only,
SHA-256 verified (`freedoom1 7323bcc1…`, `freedoom2
a8772e08…`); no WAD/demo data committed.

Baseline reproduced before edits: ladder identical to round 16
final; FULL deaths 739/253/1659/604/922/1817/473/510,
eight-death total 6977; PLAYER_ONLY sectors 198, stuck 1004;
WAKE first-contact 138/100/66/111/369/259/457/365, WAKE kills
40, sectors 163, stuck 1490, items 95; E1M1 `5eefbb22…`
tic 1244 HP 100. One variable per ladder run, falsification
rule throughout, judged on WAKE metrics
(first-contact/kills/sectors/stuck/items), not death tic.

## 1. Gravity fall, center step-up, footprint landing — reverted

Chase settle: instant step-up to center floor, descent handed
to `applyThingMomentum`'s per-tic gravity integrator (landing
on the round 16 footprint support floor) instead of instant
snap-down. WAKE kills **40 → 47**, first-contact earlier on
MAP10 (259→190) and MAP22 (457→374), but WAKE sectors
163→129, stuck 1490→1648, items 95→82, and FULL eight-death
**6977 → 5510** (E1M6 739→445, MAP10 1817→464). Mixed WAKE;
**reverted**.

## 2. Gravity fall, center landing — reverted

Same chase gravity, momentum/gravity landing floor changed
from footprint to center sector. WAKE kills **40 → 50**,
MAP22 contact earlier (457→374) but MAP10 contact later
(259→322), WAKE sectors 163→147, stuck 1490→1513, items
95→98, FULL eight-death **6977 → 5886** (MAP10 1817→559).
Mixed WAKE; **reverted**, round 16 footprint momentum
support restored.

## 3. Gravity fall to footprint, step-up only on crossing — reverted

The round 16 next-order form literally: fall to footprint
floor over tics, rise to footprint floor only when the chase
step crossed into a new center sector. FULL deaths identical
to experiment 1 (**6977 → 5510**); WAKE kills 40→48, sectors
163→135, stuck 1490→1785, items 95→82. The crossing
distinction does not separate the collapse — elevated z from
footprint support itself, interacting with the chase/attack
stack, is the driver on this corpus. **Reverted**.

## 4. Moved-only center settle — kept, identical

Center-floor settle only when the chase step actually
displaced (a blocked step no longer snaps z to the current
sector floor): ladder **identical** to baseline on all 32
rungs. Kept on documented shape (z settles on movement).

## 5. Step-height rise cap — kept, identical

On a displaced chase step, rise toward center floor capped
at documented step height (24) per step; descent unchanged.
Ladder **identical** to baseline on all 32 rungs. Kept on
documented shape.

## Verification

- Suite **188/188** (187 + 1 new D5r17 moved-only settle
  test), manual kotlinc + JUnit Platform Console, TMPDIR in
  workspace. Gradle test remains laptop/CI leg.
- **E1M1 hash unchanged** `5eefbb22…` tic 1244, HP 100,
  kills 5/17, levelComplete, replay match.
- Final ladder identical to baseline: FULL deaths
  739/253/1659/604/922/1817/473/510, eight-death **6977**;
  WAKE contact/kills/sectors/stuck/items identical;
  PLAYER_ONLY identical (sectors 198, stuck 1004). Report
  this file; QA `docs/qa/runs/2026-12-14_d5round17.json`;
  constant audit updated. No WAD/demo/commercial data
  committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Every gravity-fall form moved
WAKE kills/contact the "right" way and sectors/stuck/items
the wrong way, with FULL collapsing — the same mixed signal
as round 16's footprint settle, now shown not to be an
instant-vs-gravity or crossing distinction. Monster z
elevation on ledge-edge footprint support is where our
chase/attack stack diverges from the recorded demos;
separating which subsystem amplifies it needs instrumentation
(attack/LOS decisions at elevated z), not another settle form.

Next impact order: elevated-z attack/LOS instrumentation
(which decisions change when monster z is footprint vs
center); blood/active draws only with documented probability
evidence; spawn-draw form only with new documentation;
steering bend rate needs a corpus that survives to a revenant
shot.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
