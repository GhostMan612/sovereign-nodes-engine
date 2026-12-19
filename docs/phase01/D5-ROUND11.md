# D5 Round 11 — Trig Midpoint, Wallrun, Skull-Fly, Missile Draw (14 Dec 2026)

Glenn authorized 14 Dec 2026 19:10 CST: "Continue D5 round 11
next." Clean-room documentation/black-box only; no Doom/Boom/
MBF/OPL source consulted (search snippets surfacing code
listings were not used). Freedoom 0.13.0 workspace-only, SHA-256
verified (`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no
WAD/demo data committed.

Baseline reproduced before edits: ladder identical to round 10
final; FULL death tics 456/253/453/554/568/699/655 (seven-death
total 3638), MAP23 survived 0 kills (desync); E1M1 `9513e7a5…`
tic 1364 HP 106. One variable per ladder run, falsification
rule throughout. Death tic is a weak oracle; documented-shape
neutral keeps follow rounds 9–10 precedent.

## 1. Trig table interval midpoint — kept (documented, +96)

Documented inaccurate trigonometry table (DoomWiki): 8192 fine
angles, each entry generated at the **middle of its angle
interval** (half fine-step offset), truncated to 16.16;
orthogonal movement is therefore never exact. Our table was
generated at interval start. Fixed generation to
`sin((i + 0.5) * 2π/8192)` truncated (generated, not copied;
tangent table unchanged, candidate later).

FULL **3638 → 3734 (+96)**. Deaths: MAP03 568 → 868 (kills
10 → 3), MAP10 699 → 555, MAP22 655 → 601, E3M9 453 → 447,
E1M6/E2M4/E4M6 unchanged, MAP23 survived 0 kills. WAKE
first-contact unchanged on all 8. **Kept** as the documented
exact formula with aggregate gain. This is the first upstream
player path-drift correction; the E1M1 script needed two extra
duplicate exit-door waypoints after the drift change (round 6
precedent), then completed.

## 2. Wallrunning double-slide — kept (documented, neutral)

Documented wallrunning technical form (DoomWiki): at high
north/east momentum the move splits into two half-steps, but
slide distance is calculated using the **original momentum**
and repeated on the second half-step, doubling perceived speed
along the wall; momentum itself is not doubled. Round 7 had
implemented the split with halved slide and labeled the
double-slide unmodeled. Now implemented as documented.

FULL **3734 → 3734 (+0)**, all death tics identical to the trig
run; kills shuffled (FULL MAP10 3 → 9, E2M4 9 → 8). **Kept**
on documented shape, no aggregate regression.

## 3. Lost-soul skull-fly charge — kept (documented, +1)

Documented charge state (DoomWiki lost-soul prose): charging
moves like a missile — no friction, no pain state, no chase or
attack decisions — careening until it collides with a wall or
object, whereupon it returns to its spawn (idle) state with
momentum reset to zero; collision with an actor inflicts
3–24 damage. Previously charge was plain momentum under normal
chase updates with friction and pain.

Implemented a `charging` state: two half-steps, destination
bbox + vertical-overlap actor/object check, actor hit rolls
3–24 then ends the charge, object/wall ends it without damage,
floor/ceiling bounce, walk triggers checked. Pain draw is
still consumed but the pain state is not entered while
charging (draw placement labeled approximation). Charging flag
is in snapshot + state hash + SNSV **v11** (v1–v10 decode
preserved).

FULL **3734 → 3735 (+1)**; only E1M6 changed (456 → 457, kills
10 → 8). **Kept** documented. Unmodeled/labeled: charge launch
has no windup frames (pre-existing), pain-elemental-spawned
souls do not start charging (documented "already flying" —
candidate experiment), charge speed 20 approximation
(pre-existing).

## 4. Revenant missile parity — kept (documented, neutral)

Documented (DoomWiki revenant prose): a revenant missile homes
only if its initial state ends on an even tic; missiles spawn
with the initial state shortened by up to three tics, floored
to one; revenant initial duration 2 gives 25% guided fired on
even tics and 25% unguided fired on odd tics. Previously our
revenant missiles always homed.

Implemented: one playsim draw, `duration = max(1, 2 − (byte
and 3))`, homing iff `(tic + duration)` is even. Draw form,
tic-parity reference point, and steering rate labeled
approximation; smoke-trail draws unmodeled.

Ladder **identical** to the skull-fly run (3735 → 3735); no
corpus demo exercises a revenant shot before death. **Kept**
on documented shape.

## 5. All-missile spawn draw — kept (documented, +417 seven-death)

The shortening above is documented for missiles generally, not
only revenants. Experimented as its own variable: every
projectile spawn (player and monster) consumes one playsim
draw for the initial-state shortening; the revenant parity
draw is that same draw, not a second one.

Seven-death FULL **3735 → 4152 (+417)**: E3M9 447 → 1027,
E1M6 457 → 463, MAP22 601 → 645, E4M6 554 → 519, MAP10
555 → 377, E2M4/MAP03 unchanged. MAP23's desync survival
ended: died at 566 with 1 kill (previously survived all 4662
tics with 0 kills and nothing woken in WAKE) — recorded
plainly; a desync survival ending is not claimed as sync, and
the death-tic oracle cannot score it either way. WAKE
first-contact unchanged on all 8. **Kept** as documented
behavior with large aggregate gain on the seven scored demos.

## Verification

- Suite **181/181** (179 + 2 new: trig midpoint values,
  skull-fly charge end/pain immunity/snapshot; 2 SNSV
  assertions v10 → v11 deliberate), manual kotlinc + JUnit
  Platform Console, TMPDIR in workspace. Gradle test remains
  laptop/CI leg.
- ⚠️ **E1M1 hash changed loudly**: `9513e7a5…` →
  **`6970bef8…`** tic 1448, HP 106, kills 5/17, levelComplete,
  replay match. Causes: midpoint trig changes the player path
  (script gained two duplicate exit-door waypoints, round 6
  precedent) and the charging flag joined the state hash.
- Final ladder identical to the missile-draw run: FULL deaths
  463/253/1027/519/868/377/645, seven-death total **4152**,
  MAP23 died 566 (1 kill). Report this file; QA
  `docs/qa/runs/2026-12-14_d5round11.json`; constant audit
  updated. Banned-symbol scan of the diff: 0. No WAD/demo/
  commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 11 landed five documented
behaviors; aggregate seven-death survival rose 3638 → 4152
(+14%) and E3M9 more than doubled, but no demo completes and
single-player demos still die at 463–868. This is the largest
single-round aggregate gain since round 8, driven by two
upstream corrections (trig midpoint, missile spawn draw) —
consistent with the round 5 finding that divergence is
upstream of the draw stream, and now partly in it.

Next impact order: tangent-table midpoint form; revenant spawn
height (documented center +16 vs our z+40) and smoke-trail
draws; pain-spawned lost soul starts charging; blood/active
draws only with documented probability evidence; spawn-draw
form; sound-wake ordering; steering rates.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
