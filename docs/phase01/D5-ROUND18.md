# D5 Round 18 — Elevated-Z Attack/LOS Instrumentation (15 Dec 2026)

Glenn authorized 15 Dec 2026 00:31 CST: "Continue D5 round 18
next" (single-builder). Clean-room documentation/black-box only;
no Doom/Boom/MBF/OPL source consulted. Freedoom 0.13.0
workspace-only, SHA-256 verified (`freedoom1 7323bcc1…`,
`freedoom2 a8772e08…`); no WAD/demo data committed.

Baseline reproduced before edits (instrumentation ladder
identical to round 17 final on all 32 rungs): FULL deaths
739/253/1659/604/922/1817/473/510, eight-death total 6977;
PLAYER_ONLY sectors 198, stuck 1004; WAKE first-contact
138/100/66/111/369/259/457/365, WAKE kills 40, sectors 163,
stuck 1490, items 95; E1M1 `5eefbb22…` tic 1244 HP 100. One
variable per ladder run, falsification rule throughout, judged
on WAKE metrics, not death tic.

## 1. Shadow instrumentation — kept, ladder identical

`Simulator.zShadow` (diagnostic only: excluded from state hash,
snapshot and saves, consumes no RNG, alters no decision;
surfaced in the corpus report/CLI as `zshadow=`). On the
unmodified center-settle trajectory it evaluates, for every
monster decision, the counterfactual at footprint-elevated z
(footprint floor above center floor) and counts flips:

- Exposure: chase sight checks 944,014 FULL / 1,101,868 WAKE;
  footprint delta > 0 on 152,275 / 223,030 of them, max delta
  144 units. Ledge-edge overlap is common, not exotic.
- Wake sight flips: **0** (both rungs, all 8 demos).
  Continuous-fire re-queue flips: **0**. Arch-vile flame LOS
  flips: **0**. Elevated z does not wake monsters earlier.
- Chase sight flips: 3,936 to-see / 148 to-blind FULL;
  8,770 / 314 WAKE. Attack-decision gate flips: 1,154 FULL
  (WAKE decides no attacks by construction).
- Step-gate flips (destination step check fails at actual z,
  passes at footprint-elevated z; candidate-trial count, so
  inflated by direction retries): 289,221 FULL / 446,377 WAKE,
  concentrated E2M4/MAP10/E1M6/MAP22.
- Entity thing/player blocks with no z overlap: 503 FULL /
  560 WAKE. Attack executions at footprint delta > 0:
  melee 14, hitscan 98, missile 38 FULL — small.

## 2. Entity 3D collision — reverted (mixed WAKE)

Documented thing collision is a 3D bounding-box test; the
player side got vertical overlap in round 6, the entity side
(`tryMoveEntity` thing/player blocks) was still z-insensitive.
Adding vertical overlap there: WAKE kills 40→41, stuck
1490→1291, contact identical, but sectors 163→156 and items
95→86; FULL eight-death 6977→7113 (MAP22 473→609, kills
52→50). Mixed WAKE; **reverted** under the falsification rule,
same as the round 17 gravity forms. Shadow counter kept.

## 3. Footprint-settle isolation A–D — all reverted, amplifier found

Temporary diagnostic forms on top of shadow instrumentation,
each one variable from the previous, all reverted after
measurement; center settle stands:

- **A. Footprint settle alone** (moved-only, rise capped 24):
  reproduced the round 16 collapse exactly — FULL
  6977→**4334**, WAKE kills 40→55, contact earlier MAP10
  259→190 / MAP22 457→374, sectors 163→162, stuck 1490→1665,
  items 95→84.
- **B. A + LOS eye z neutralized to center floor** (wake,
  chase, continuous, arch-vile): no recovery — FULL
  4334→**4177**, WAKE sectors 162→176 but stuck 1665→2987,
  items 84→78. LOS eye alone is not the amplifier.
- **C. A + step gate neutralized to center floor**
  (destination + opening step checks): most of the collapse
  recovered — FULL 4334→**6216**, WAKE sectors 162→194,
  items 84→102, kills 55→40, stuck 1665→1546, MAP10 contact
  back to 259 (MAP22 374→567). The step gate is the primary
  amplifier: footprint-elevated z lets monsters climb ledges
  the recorded demos say they do not climb, and the WAKE
  sectors/stuck/items damage follows from where they end up
  standing, not from seeing or attacking sooner.
- **D. A + both neutralized**: FULL **7146** (+169 vs
  baseline; 7/8 death tics identical, MAP10 1817→1986), WAKE
  sectors 164, kills 43, stuck 1513, items 89, contact
  identical all 8. Mixed WAKE and not a documented form —
  diagnostic only, **reverted**. Residual elevated-z effects
  (projectile spawn height, collision overlap, melee) are
  near-neutral once step gate and LOS eye are held at center.

Conclusion: monster z elevation on ledge-edge footprint
support harms through the **step gate first, LOS eye second**;
wake/continuous/arch-vile sight and attack execution are not
material. Center-sector settle remains the model that matches
the demos; the player-side footprint support (round 15) does
not transfer to monster chase settle.

## Verification

- Suite **189/189** (188 + 1 new D5r18 shadow test), manual
  kotlinc + JUnit Platform Console, TMPDIR in workspace.
  Gradle test remains laptop/CI leg.
- **E1M1 hash unchanged** `5eefbb22…` tic 1244, HP 100,
  kills 5/17, levelComplete, replay match.
- Final ladder identical to baseline: FULL deaths
  739/253/1659/604/922/1817/473/510, eight-death **6977**;
  WAKE/PLAYER_ONLY identical. Report this file; QA
  `docs/qa/runs/2026-12-15_d5round18.json`; constant audit
  updated. No WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 18 was instrumentation and
isolation: the elevated-z amplifier is identified (step gate,
then LOS eye), no behavior change survived the falsification
rule, and the corpus is exactly where round 17 left it.

Next impact order: bbox support form itself (which lines/sectors
should count toward footprint floor — the opening form may
overestimate support at ledge edges, for player and monster
alike, judged PLAYER_ONLY/WAKE); blood/active draws only with
documented probability evidence; spawn-draw form only with new
documentation; steering bend rate needs a corpus that survives
to a revenant shot.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
