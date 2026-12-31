# D5 Round 10 — Flying Ceiling, Amnesia, Missile Curve, Spawn Draw (14 Dec 2026)

Glenn authorized 14 Dec 2026 18:18 CST: "Continue D5 round 10
next." Clean-room documentation/black-box only; no Doom/Boom/
MBF/OPL source consulted (a search snippet surfacing a code
listing was not used). Freedoom 0.13.0 workspace-only, SHA-256
verified (`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no
WAD/demo data committed.

Baseline reproduced before edits: ladder identical to round 9
final; FULL death tics 421/253/453/554/568/699/655 (seven-death
total 3603), MAP23 survived 0 kills (desync); E1M1 `dd986f48…`
tic 1364 HP 106. One variable per ladder run, falsification
rule throughout. Workspace EDQUOT truncated two ladder writes
mid-round; ladder output was then streamed FULL/WAKE-only and
rerun complete (16/16 rungs). Regenerable prior-round classes/
zip/duplicate Freedoom copy deleted to relieve quota; evidence
files kept.

## 1. Flying altitude ceiling + climb-to-gain — kept (documented)

Documented flying restrictions (DoomWiki monster behavior,
flying movement): a flying monster can only fly as high as the
highest height it has been on, and gains new altitude only by
climbing up against an obstacle. Modeled with a per-thing
attained ceiling (`maxAltitudeRaw`, spawn z initially; entering
a higher-floor sector raises it to floor + hover offset):

- Strict form (rise above ceiling only on a fully blocked
  step): FULL **3603 → 3521 (−82)**, E1M6 421 → 339.
- Blocked-desired form (rise also when the desired direction
  is blocked but a detour step succeeds — climbing against the
  obstacle in its path): FULL **3603 → 3638 (+35)**, E1M6
  421 → 456, kills 10 → 14; all other death tics unchanged,
  WAKE contact identical on all 8 (MAP22 WAKE kills 4 → 1).
  **Kept.** Blocked-desired form labeled approximation.

Ceiling is in snapshot + state hash + SNSV **v10** (v1–v9
decode preserved; pre-v10 ceiling restarts at current z).

## 2. Lost-soul target amnesia — kept (documented, neutral)

Documented: lost souls damaged by other monsters forget their
targets after a single counterattack, successful or not, and
pursue the player again. Implemented for type 3006 after both
melee counterattack and charge launch against a monster target.
Ladder FULL/WAKE **identical** to the flying-ceiling run
(3638 → 3638); no corpus demo exercises it before death.
Kept on documented shape. Wall-hit spawn-state return remains
unmodeled, labeled.

## 3. Missile curve half-distance form — kept (documented, neutral)

Documented form replacing the invented +48/+96 bonuses:
cyberdemon, spiderdemon, revenant and lost soul consider only
half the distance for missile probability (the vanilla
hardcoding MBF21 RANGEHALF describes), cyberdemon additionally
boosted at distance (HIGHERMPROB). Curve constants remain
labeled approximation. FULL total **3638 → 3638**, E1M6 kills
13 → 14, everything else identical. Kept on documented shape.

## 4. Spawn-draw form — experimented, reverted

Documented: each monster's spawn state is randomly reduced at
level start with a minimum of one tic. Experimented form
`lookTics = max(1, 10 − draw % 10)` replacing `draw % 10`:
FULL **3638 → 3319 (−319)** (MAP10 699 → 339, MAP22 655 → 555,
partly offset by MAP03 568 → 669). **Reverted** per
falsification rule; no reduction-range sweep against the
oracle. `draw % 10` stands, labeled approximation.

## Verification

- Suite **179/179** (178 + 1 new D5r10 amnesia/ceiling test;
  2 SNSV assertions v9 → v10 deliberate), manual kotlinc +
  JUnit Platform Console, TMPDIR in workspace. Gradle test
  remains laptop/CI leg.
- ⚠️ **E1M1 hash changed loudly**: `dd986f48…` → **`9513e7a5…`**
  tic 1364, HP 106, kills 5/17, levelComplete, replay match.
  Behavior identical; the hash moved because the new
  maxAltitudeRaw state field joined the state hash (round 8
  moveCount precedent).
- Final ladder = missile run above (spawn experiment reverted):
  FULL death tics 456/253/453/554/568/699/655, total **3638**,
  MAP23 survived 0 kills (desync). Report this file; QA
  `docs/qa/runs/2026-12-14_d5round10.json`; constant audit
  updated. No WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 10 landed three documented
behaviors (flying ceiling/climb +35 aggregate, amnesia and
missile half-distance neutral) and falsified the spawn-draw
minimum-one form. MAP23 survival remains desync (0 kills).

Next impact order: lost-soul wall-hit spawn-state return and
charge momentum/altitude; player path-drift (use misses were
184–382 units out at round 8 — upstream movement/collision);
revenant missile parity/homing form; blood/active draws only
with documented probability evidence.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
