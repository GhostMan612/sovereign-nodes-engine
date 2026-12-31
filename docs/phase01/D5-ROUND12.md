# D5 Round 12 — Tangent Midpoint, Revenant Spawn/Smoke, Pain Souls (14 Dec 2026)

Glenn authorized 14 Dec 2026 20:19 CST: "Continue D5 round 12
next." Clean-room documentation/black-box only; no Doom/Boom/
MBF/OPL source consulted. Freedoom 0.13.0 workspace-only,
SHA-256 verified (`freedoom1 7323bcc1…`, `freedoom2
a8772e08…`); no WAD/demo data committed.

Baseline reproduced before edits: ladder identical to round 11
final; FULL deaths 463/253/1027/519/868/377/645 (seven-death
total 4152), MAP23 died 566 (1 kill); eight-death total 4718.
One variable per ladder run, falsification rule throughout.
Every experiment this round was corpus-neutral with the ladder
**identical** to baseline — no corpus demo exercises a
revenant shot, pain-elemental spawn/death, or tangent lookup
in the playsim before the console player dies. All changes are
documented behavior kept on documented shape (rounds 9–11
neutral-keep precedent); none is claimed as a corpus gain.

## 1. Tangent table interval midpoint — kept (documented, neutral)

Documented inaccurate trigonometry table (DoomWiki): the
tangent table has 2048 entries and, for all ranges, each entry
is generated from the middle value of its interval. Our
tangent table was generated at interval start (round 11 fixed
sine only). Now `tan((i + 0.5) * 2π/8192)` truncated,
generated not copied.

Ladder **identical** (4718 → 4718): `Angles.tan` has no
playsim caller (renderer/test only), so this closes the
documented-form gap without touching demo sync.

## 2. Revenant missile spawn height — kept (documented, neutral)

Documented (DoomWiki revenant prose): revenant missiles are
uniquely spawned 16 units above the center of the body
(shoulder launchers), letting them fire over obstacles. Height
56 → spawn at z+44; ours used the generic z+(height−16) = z+40.

Ladder **identical**. No corpus demo exercises a revenant shot
before death (round 11 finding stands).

## 3. Revenant steering cadence — kept (documented, neutral)

The tracer seek action acts only on tics divisible by four —
the documented mechanism behind spawn-parity homing (round
11). Our homing bend ran every tic. Now steering applies only
when `tic % 4 == 0`; bend rate remains labeled approximation.

Ladder **identical**.

## 4. Smoke-trail draw — kept (documented consumption, neutral)

The same seek action spawns the gray smoke puff, and smoke
trail spawns consume playsim RNG (documented; total calls
depend on missile flight time). Implemented one playsim draw
per steering/puff action; draw count/form labeled
approximation.

Ladder **identical**.

## 5. Pain-elemental souls charge on spawn — kept (documented, neutral)

Documented (DoomWiki pain elemental prose): spawned lost
souls begin their existence with a charge forward at the
elemental's target. Ours only charged under the MBF beta
emulation flag. Now vanilla: soul spawns just clear of the
elemental's bbox toward the target at the elemental's height
(offset form labeled approximation) and immediately enters
the round 11 skull-fly charge. The beta flag no longer gates
this behavior.

Ladder **identical**.

## 6. Pain-elemental 21-soul cap — kept (documented, neutral)

Documented: with 21 or more lost souls in the level, pain
elementals produce nothing when they attack. Implemented as a
live-soul count check before spawning.

Ladder **identical**.

## 7. Pain-elemental death spawns three souls — kept (documented, neutral)

Documented: on death the pain elemental explodes spawning
three lost souls. This was previously unimplemented entirely.
Souls spawn at triangle offsets around the elemental pursuing
its target (offset/targeting form labeled approximation).

Ladder **identical**.

## Verification

- Suite **183/183** (181 + 2 new: tangent midpoint values,
  pain souls charge-on-spawn + three-on-death), manual
  kotlinc + JUnit Platform Console, TMPDIR in workspace.
  Gradle test remains laptop/CI leg.
- **E1M1 hash unchanged** `6970bef8…` tic 1448, HP 106,
  kills 5/17, levelComplete, replay match.
- Final ladder identical to baseline: FULL deaths
  463/253/1027/519/868/377/645, seven-death total **4152**,
  MAP23 died 566 (1 kill), eight-death total 4718. Report
  this file; QA `docs/qa/runs/2026-12-14_d5round12.json`;
  constant audit updated. Banned-symbol scan of the diff: 0.
  No WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 12 landed seven documented
behaviors, all corpus-neutral because the corpus never reaches
them before death; aggregate survival is unchanged at 4152
(seven-death). The value is closing documented-form gaps
(tangent table, revenant spawn/steering/smoke, pain-elemental
spawn/cap/death) that a longer-lived demo or real play would
exercise, without fitting noise.

Next impact order: blood/active draws only with documented
probability evidence; spawn-draw form; sound-wake ordering;
steering bend rate; player path-drift upstream
movement/collision; revenant/pain behaviors need a corpus
that survives to exercise them (commercial demos untested by
rule, or longer Freedoom demos).

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
