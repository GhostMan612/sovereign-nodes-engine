# D5 Round 27 — Movement Exactness, In-Sync Windows (15 Dec 2026)

Glenn authorized 15 Dec 2026 18:33 CST "D5 round 27: movement
exactness in-sync windows". Single-builder. Clean-room
documentation/black-box only; no Doom/Boom/MBF/OPL source
consulted (search snippets surfacing code listings were not
used). Freedoom 0.13.0 workspace-only, SHA-256 verified
(`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no WAD/demo
data committed.

Baseline reproduced identical to round 26 final before edits:
FULL deaths 739/253/1659/604/922/1817/473/510, eight-death
6977, kills 52; PLAYER_ONLY sectors 198, stuck 1004, items 70;
WAKE kills 40, sectors 163, stuck 1490, items 95; E1M1
`5eefbb22…` tic 1244 HP 100. One variable per run, judged
PLAYER_ONLY first (sectors/stuck/items), WAKE/FULL as
falsification; keep only non-mixed or documented forms.

## Window trace (workspace harness, PLAYER_ONLY)

Per-tic position/momentum/displacement/sector/events in the
two provably-in-sync windows from round 26:

- **MAP03 299–1083**: use 299 HIT sp31 at 299,901 (door sector
  239); player backs out, re-enters, climbs stairs z 0→8→16→24
  (tics 371–375), wall contact t377 (momY zeroed), repeated
  blocked/axis outcomes at t450/545/607/685/817/901/1000/1073;
  sector stall from 582; use 1083 MISS at 252,601. Geometry is
  stair steps + diagonal walls + thing-dense rooms; no single
  stuck segment — displacement keeps happening along a wrong
  route.
- **MAP22 415–667**: wall grind t427–435 at x=-148 (slide
  vertical only, momX repeatedly zeroed), fall t461–462
  (z 8→5→2 airborne, no friction), long strafe run t597–623,
  diagonal slide t623–624, use 667 MISS at 64,-1827. Again
  movement resolves every tic; route drift, not wedging.

Kept diagnostic: `Simulator.moveStats` (excluded from hash/
snapshot/saves, no RNG) counts step outcomes — full/slide/
axisX/axisY/blocked, half-step tics, tryMove rejection reasons
(thing/line/step/headroom, speculative attempts included) —
appended to the corpus trace as `move=`. Final ladder is
byte-identical to baseline once `move=` is stripped.

## Experiments (all reverted; PLAYER_ONLY vs 198/1004/70)

Identical PLAYER_ONLY (form not exercised differently):
line bbox-overlap + box-crosses-infinite-line replacing
segment-vs-box; support-line bbox+cross in `bboxFloorCeil`;
walk-trigger bbox side-change replacing center crossing;
use range 64→80; half-step threshold `>`15 → `>=`15.

Falsified (worse PLAYER_ONLY):
- No axis fallback (slide-or-stop): sectors 144, stuck 5963,
  items 52. Axis fallback is load-bearing; slide alone fails
  often at corners.
- Half-step split on |mom|>15 (south/west too): sectors 186,
  stuck 2784, items 67. Positive-only split stands
  (documented).
- Step-up `>=`24 blocks (24-step refused): sectors 197,
  stuck 1038. `>`24 stands; 24-unit steps are climbable.
- Vertical update before movement: sectors 188, stuck 1075,
  items 69.
- Sector lookup at raw fixed-point instead of whole-unit
  truncation: sectors 196, stuck/items/final positions
  identical — attribution only, no movement change.

Mixed (sectors up, stuck/items down; reverted per rule):
- Turn after thrust: sectors 206, stuck 1138, items 67.
- Friction rounding instead of truncation: sectors 210,
  stuck 1230, items 71.
- Thrust rounding: sectors 178, stuck 986, items 73.
- Slide along fine-angle-quantized line direction: sectors
  198, stuck 1405, items 66. Exact projection stands.

## Thing-overlap form — PLAYER_ONLY signal, not kept

Standing form is asymmetric whole-unit floor:
`|diff shr 16| < radiusSum` (negative diffs floor away from
zero, so blocking depends on approach side). Symmetric
fixed-point overlap `|diff| < radiusSum<<16` (equivalently
truncation toward zero):

- PLAYER_ONLY improves: sectors 198→204, stuck 1004→892,
  items 70. MAP03 sectors 26→28, items 18→20, stuck 71→42;
  MAP22 stuck 74→29; E4M6 sectors 13→23. Mixed per demo:
  E3M9 sectors 51→48, MAP10 sectors 44→41, items 9→8.
- WAKE mixed: kills 40→54, sectors 163→176, but items
  95→85, stuck 1490→2506.
- FULL collapses: eight-death 6977→5228 (E3M9 1659→762,
  MAP10 1817→1270), kills 52→56, items 73→83.
- Unified bbox form (symmetric thing + line/support cross +
  pickup bbox) same verdict: PLAYER_ONLY 204/892/70, WAKE
  kills 52/sectors 175/items 93/stuck 2264, FULL 5228.
  Entity-side symmetric overlap too: WAKE worse (kills 42,
  sectors 132, items 74, stuck 1888), FULL 5102.
- Pickup bbox overlap on top: PLAYER_ONLY identical.

Per the falsification rule (mixed WAKE + FULL collapse),
reverted; asymmetric form stands, recorded in code at the
standing form. Inference labeled: either the asymmetric form
is the documented-shape truth and the PLAYER_ONLY gain is
oracle noise, or a compensating consumer (monster motion /
draw order) is still missing — same bracket shape as rounds
19–25. Do not retest without a new compensating candidate.

## Verification

- Suite **192/192** (core 145, vanilla 34, ext 8, tools 5;
  +1 D5r27 move-stats diagnostic test), manual kotlinc +
  JUnit Platform Console, TMPDIR in workspace. Gradle test
  remains laptop/CI leg.
- Final ladder byte-identical to baseline modulo `move=`
  field, all 32 rungs; FULL eight-death **6977**, corpus
  **0/8**. E1M1 anchor unchanged `5eefbb22…` tic 1244,
  HP 100, kills 5/17, levelComplete, replay match.
- Report this file; QA
  `docs/qa/runs/2026-12-15_d5round27.json`. No
  WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 27 falsifies or neutralizes
every movement form in the in-sync windows; the one
PLAYER_ONLY-positive form (symmetric thing overlap) fails
WAKE/FULL falsification. Movement resolution itself looks
exact-form; remaining divergence is upstream of these forms
or in a compensating consumer not yet identified.

Next impact order: weapon aim form on E2M4 (round 26
secondary); thing-overlap retest only paired with a new
compensating candidate; draw consumers stay parked.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
