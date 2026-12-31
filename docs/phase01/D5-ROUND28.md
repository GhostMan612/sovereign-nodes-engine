# D5 Round 28 — Weapon Aim Form, E2M4 First (15 Dec 2026)

Glenn authorized 15 Dec 2026 19:54 CST "D5 round 28: weapon
aim form E2M4". Single-builder. Clean-room documentation/
black-box only; no Doom/Boom/MBF/OPL source consulted.
Freedoom 0.13.0 workspace-only; no WAD/demo data committed.
Sequence per the prepared plan
(`~/workspace/proactivity/doom-d5-round28-2026-12-15/`):
shot trace, then fixes 1-4 one variable at a time, judged
WEAPON rung first (kills/shots, E2M4 headline), PLAYER_ONLY
must stay identical, WAKE/FULL as falsification. Keep only
non-mixed or documented forms.

Baseline reproduced identical to round 27 final before edits:
FULL deaths 739/253/1659/604/922/1817/473/510, eight-death
6977, kills 52; PLAYER_ONLY sectors 198, stuck 1004, items
70; WEAPON kills 18, sectors 187, stuck 950, items 79; WAKE
kills 40, sectors 163, stuck 1490, items 95.

## Shot trace (diagnostic kept)

`Simulator.shotStats` (excluded from hash/snapshot/saves, no
RNG, no decision change), appended to the corpus trace as
`aim=`: per player hitscan pellet — hit / vertical reject /
wall-blocked candidate / beyond-2048 candidate / lateral
near-miss (excess <=64u) / clean miss, nonzero-slope count,
shootable specials crossed vs activated. Ladder after
instrumentation byte-identical to baseline modulo `aim=`.

WEAPON rung, headline reads:

- **E2M4**: 157 shots, 240 pellets, **31 pellet hits, 0
  kills**; wall-blocked 102, lateral-near 85, clean 22,
  vertical 0, slope nonzero 63/240, G crossed 0. Pellets do
  connect — damage spreads across targets without finishing
  any — but most miss into walls or laterally. Aim geometry
  is not obviously broken; target placement (path drift,
  round 26) remains consistent.
- Corpus WEAPON: vertical rejects ~0 everywhere (E3M9 1,
  MAP22 1); slope is not the divergence. Wall + lateral
  dominate every demo. G-trigger crossed 0 in all 32 rungs;
  beyond-range candidates existed but were all wall-blocked
  first (classification only, see fix 4).

## Fixes 1-4, one variable each

1. **G-trigger reachability — KEPT (documented form,
   corpus-identical).** Nearest shootable special crossed
   before wall/thing termination activates, including on a
   clean miss; a switch in front of a thing absorbs the
   pellet; nothing past the terminating hit activates.
   Previously unreachable on a miss, and every crossed
   special fired at any distance after a thing hit. Ladder
   byte-identical to trace run (G crossed 0 corpus-wide);
   new test `D5r28 shootable special activates on clean
   miss, shot stats count`.
2. **Autoaim slope occlusion — FALSIFIED, reverted.**
   Candidate rejected when a blocking wall (eye-height
   opening test) crosses facing before its center: WEAPON
   kills 18->16, E2M4 pellet hits 31->11, slope-nonzero
   63->10, wall-blocked 102->122; WAKE sectors 163->160,
   items 95->94, stuck 1490->1475, kills 40; FULL deaths/
   kills identical 6977/52; PLAYER_ONLY identical. Mixed/
   worse on the judged rung. Inference labeled: either the
   documented trace tolerates candidates our eye-height
   facing-ray form rejects (lateral offset, opening height
   under slope), or occlusion-free slope is compensating
   for path drift. Recorded in code at `autoaimSlopeRaw`.
3. **Entry-distance ordering — FALSIFIED, reverted.**
   `along - sqrt(radius^2-lateral^2)` for wall ordering and
   nearest-thing selection: WEAPON/WAKE/PLAYER_ONLY
   identical, but FULL MAP10 death 1817->898, eight-death
   6977->6058, kills 52->50. Center-distance ordering
   stands; recorded in code.
4. **2048 range cap — KEPT (documented form,
   behavior-identical).** Thing selection capped at
   maxRange like the wall ray. Only diagnostic
   classification moved (wall-blocked -> beyond-range,
   e.g. E2M4 WEAPON wall 102->80, range 0->22); every
   aggregate, death tic, and hash identical.

Draw-order variants (damage-on-hit only, all-spread-then-
damage) stayed parked per plan: fixes 1-4 did not move
WEAPON kills materially, and draw consumers falsified ahead
of geometry in rounds 19-25. Dispersal form (documented
byte-difference), first-shot accuracy, and weapon timing
were not varied this round for the same reason; trace shows
misses are wall/lateral, not vertical or timing-shaped.

## Verification

- Suite **193/193** (core 146, vanilla 34, ext 8, tools 5;
  +1 D5r28 G-trigger/shot-stats test), manual kotlinc +
  JUnit Platform Console, TMPDIR in workspace. Gradle test
  remains laptop/CI leg.
- Final ladder aggregates identical to baseline all four
  rungs; FULL eight-death **6977**, corpus **0/8**,
  PLAYER_ONLY 198/1004/70 identical. E1M1 anchor unchanged
  `5eefbb22...` (kept fixes corpus-identical; no E1M1-path
  behavior change).
- Report this file; QA
  `docs/qa/runs/2026-12-15_d5round28.json`; clean-room
  source log updated. No WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 28 keeps two documented-
form bug fixes (G-trigger reachability, range cap) that the
corpus never exercises, falsifies slope occlusion and
entry-distance ordering, and shows E2M4 pellets connect 31
times without a kill while most miss wall/lateral — weapon
aim form is not the upstream divergence. Hunt returns
upstream (path drift / compensating consumer); symmetric
thing-overlap retest still needs a compensating candidate;
draw order stays parked.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no
merge, no CI, main untouched).
