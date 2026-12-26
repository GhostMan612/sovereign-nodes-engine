# D5 Round 13 — Spawn Draw, Sound-Wake Ordering, Player Bbox (14 Dec 2026)

Glenn authorized 14 Dec 2026 20:52 CST: "Continue D5 round 13
next." Clean-room documentation/black-box only; no Doom/Boom/
MBF/OPL source consulted (search snippets surfacing code
listings were not used). Freedoom 0.13.0 workspace-only,
SHA-256 verified (`freedoom1 7323bcc1…`, `freedoom2
a8772e08…`); no WAD/demo data committed.

Baseline reproduced before edits: ladder identical to round 12
final; FULL deaths 463/253/1027/519/868/377/645, MAP23 died
566; eight-death total 4718, seven-death (excl. MAP23) 4152;
E1M1 `6970bef8…` tic 1448 HP 106. One variable per ladder
run, falsification rule throughout.

## 1. Spawn draw for every map thing — reverted

Hypothesis: the documented spawn-state shortening draw is
consumed by every spawned thing, not only monsters (monsters
use it for the look offset, others discard). Ladder: FULL
seven-death 4152 → 3344 (−808; E3M9 1027→543, MAP03
868→621), MAP23 desync-survived again. **Reverted**; monster-
only spawn draw (`draw % 10`) stands. No sweep.

## 2. Sound-wake ordering — deferral reverted, persistence kept

Documented (DoomWiki sound propagation prose): gunfire floods
sectors and sets a per-sector sound target; monsters check it
in their look action; once set it is not unset, and monsters
appearing in the sector later (spawned, teleported,
resurrected) wake as if the sound happened while they were
there.

- **Full deferral** (all sound waking deferred to look-state
  expiry): FULL seven-death 4152 → 3887 (−265), WAKE contact
  later on E1M6/MAP10. **Reverted** — our look cadence
  (~10 tics, spawn-reduced) is evidently not the documented
  check rhythm, or instant waking for present hearers is the
  closer approximation. No parameter sweep against the oracle.
- **Persistence only** (kept): instant waking for present
  hearers stands; heard sectors join a persistent
  sound-target set, and an idle monster in such a sector
  wakes (ambush: gains alertness) at its next look expiry.
  Ladder: eight-death total 4718 → **5261 (+543)**, all of it
  E1M6 463 → 1006 (kills 9→11); every other death tic
  unchanged, WAKE contact identical on all 8. Sound-target
  sectors join snapshot + state hash + SNSV **v12**
  (v1–v11 decode preserved).

## 3. Player-thing bbox at full fixed-point precision — reverted

Player path-drift candidate: thing-collision overlap was
truncated to whole units (`shr 16`), losing sub-unit
clearance at thing corners. Full raw-precision overlap:
FULL eight-death 5261 → 4898 (−363; E1M6 1006→671).
**Reverted**; whole-unit truncation stands (it is apparently
the closer approximation of the documented bbox test as
implemented with integer thing positions).

## Verification

- Suite **184/184** (183 + 1 new D5r13 persistent-sound test;
  2 SNSV assertions v11→v12 deliberate), manual kotlinc +
  JUnit Platform Console, TMPDIR in workspace. Gradle test
  remains laptop/CI leg.
- ⚠️ **E1M1 hash changed loudly**: `6970bef8…` →
  **`aa1b6949…`**, tic 1448, HP 106, kills 5/17,
  levelComplete, replay match — behavior identical, hash
  moved because sound-target sectors joined the state hash
  (round 8/10 precedent).
- Final FULL deaths 1006/253/1027/519/868/377/645/566,
  eight-death total **5261**, seven-death (excl. MAP23)
  4695. Report this file; QA
  `docs/qa/runs/2026-12-14_d5round13.json`; constant audit
  updated. Banned-symbol scan of the diff: 0. No
  WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 13's kept change is the
largest single-demo gain since round 11 (E1M6 more than
doubled), from a documented mechanism; two falsified
experiments (spawn draw scope, bbox precision) and one
falsified ordering form (full look deferral) are recorded
with numbers, not swept.

Next impact order: look-cadence form (per-monster idle frame
durations vs flat ~10) — the deferral falsification points
there; blood/active draws only with documented probability
evidence; steering bend rate; player path-drift upstream
movement/collision; revenant/pain behaviors need a corpus
that survives to exercise them.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
