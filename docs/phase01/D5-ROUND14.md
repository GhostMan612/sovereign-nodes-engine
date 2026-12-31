# D5 Round 14 — Look Cadence, Thinker Order (14 Dec 2026)

Glenn authorized 14 Dec 2026 21:33 CST: "Continue D5 round 14
next." Clean-room documentation/black-box only; no Doom/Boom/
MBF/OPL source consulted (search snippets surfacing code
listings were not used). Freedoom 0.13.0 workspace-only,
SHA-256 verified (`freedoom1 7323bcc1…`, `freedoom2
a8772e08…`); no WAD/demo data committed.

Baseline reproduced before edits: ladder identical to round 13
final; FULL deaths 1006/253/1027/519/868/377/645/566,
eight-death total 5261; E1M1 `aa1b6949…` tic 1448 HP 106.
One variable per ladder run, falsification rule throughout.

## 1. Per-monster idle frame duration — kept, neutral

Documented (DoomWiki monster behavior prose): idle monsters
loop their first two walking frames; the cacodemon data table
lists a single idling frame. Idle/look cadence is now registry
data (`idleFrameTics`): 10 tics common, cacodemon 15 (labeled
approximation for the single slower frame). Spawn shortening
draw and look-expiry reset both use the per-monster duration
(`draw % idleFrameTics`, reset `idleFrameTics - 1`), including
lost-soul charge-end return to idle.

Ladder: eight-death total **5261 → 5261**, every death tic and
WAKE contact unchanged; MAP22 kills 7→8. Kept on documented
shape, no aggregate regression. Steering bend rate was not
changed: no corpus demo exercises a revenant shot before death
(round 12), so a bend-rate change is unmeasurable here and
would be oracle-blind.

## 2. Sector lights before things — reverted

Thinker-order candidate: run sector-light thinkers (which
consume playsim RNG for flicker/blink) before monster things
instead of last. Ladder: eight-death **5261 → 3635 (−1626)**,
seven of eight demos worse. **Reverted**; lights stay last.
The current order (player, weapon, things, pickups, movers,
lights) is evidently much closer than lights-first.

## 3. Sector movers before things — rejected as oracle-only

Movers (doors/lifts) before monster things: eight-death
5261 → 5321 (+60), all of it MAP23 (566→626), every other
death tic and WAKE contact identical. **Rejected despite the
gain**: no documented basis — mover thinkers are created when
triggered, after map things exist, so things-first is the
documented-shape order; a single-demo +60 is exactly the
oracle-fitting the falsification rule exists to block. Recorded
with numbers, not kept.

## Verification

- Suite **185/185** (184 + 1 new D5r14 idle-cadence test),
  manual kotlinc + JUnit Platform Console, TMPDIR in
  workspace. Gradle test remains laptop/CI leg.
- **E1M1 hash unchanged** `aa1b6949…`, tic 1448, HP 106,
  kills 5/17, levelComplete, replay match.
- Final ladder identical to the idle-duration run: FULL deaths
  1006/253/1027/519/868/377/645/566, eight-death total
  **5261**. Report this file; QA
  `docs/qa/runs/2026-12-14_d5round14.json`; constant audit
  updated. Banned-symbol scan of the diff: 0. No
  WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 14 is a neutral documented
cadence correction plus two thinker-order falsifications; the
aggregate has plateaued at 5261 across rounds 13–14, which
says the remaining divergence is not in idle cadence or in
lights/movers ordering at this granularity.

Next impact order: blood/active draws only with documented
probability evidence; player path-drift upstream
movement/collision (PLAYER_ONLY rung metrics, not death tic);
spawn-draw form revisit only with new documentation; steering
bend rate needs a corpus that survives to a revenant shot.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
