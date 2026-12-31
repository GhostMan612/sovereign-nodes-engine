# D5 Round 22 — Spawn Phase Form (15 Dec 2026)

Glenn authorized 15 Dec 2026 14:16 CST "Continue D5 round 22:
spawn phase form". Single-builder. Clean-room
documentation/black-box only; no Doom/Boom/MBF/OPL source
consulted. Research basis:
`spawn-chase-cadence-research-2026-12-15.md` (workspace).
Freedoom 0.13.0 workspace-only, SHA-256 verified
(`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no WAD/demo
data committed.

Baseline reproduced identical to round 21 final on all 32
rungs before edits: FULL deaths 739/253/1659/604/922/1817/
473/510, eight-death total 6977; WAKE kills 40 / sectors 163 /
stuck 1490 / items 95, contact 138/100/66/111/369/259/457/365;
PLAYER_ONLY sectors 198, stuck 1004, items 70; E1M1
`5eefbb22…` tic 1244 HP 100. One variable per ladder run,
falsification rule throughout (mixed WAKE reverts even if
FULL rises), PLAYER_ONLY must stay identical.

## Why

Research found an untested spawn form with documentation
behind it: missile initial states are "shortened by up to
three (floored to one)" (DoomWiki revenant prose; the 25%
parity arithmetic forces a uniform reduction 0–3), and each
monster's spawn state at level start "is randomly reduced
(with a minimum of one)" in the same paragraph. Candidate
unified form (assumed for monsters):
`remaining = max(1, idleBase − (byte & 3))`, same draw count
and order as the standing `draw % idleBase`, pure first-look
phase change. Rounds 19–20 falsified active/blood draws on
the old phase; if phase is wrong, correct draws still desync.

## Experiments

1. **Spawn 0–3, remaining−1 counter mapping — reverted,
   mixed WAKE.** `lookTics` counts down to the look check
   (idle reset uses `idleFrameTics−1`), so remaining duration
   R maps to R−1 (idle 10 → lookTics 6–9). PLAYER_ONLY
   identical (198/1004/70), WEAPON identical. WAKE kills
   40→46 and contact earlier on 5/8, but sectors 163→139,
   stuck 1490→2123, items 95→90; FULL 6977→3843 (deaths
   520/253/522/612/524/396/566/450). Mixed WAKE + FULL
   collapse. **Reverted.**
2. **Spawn 0–3, direct counter mapping — reverted, mixed
   WAKE.** `lookTics = max(1, idle − (draw & 3))` (idle 10 →
   7–10), resolving the one-tic mapping ambiguity in the
   research contrast. PLAYER_ONLY/WEAPON identical. WAKE
   stuck 1490→1254 but kills 40→38, sectors 163→141, items
   95→84, contact later on 5/8; FULL 6977→3895 (deaths
   369/253/443/303/712/526/832/457). Mixed WAKE + FULL
   collapse. **Reverted.**

Both mappings falsified, so the sequential candidates
(reaction decrement cadence, first-Chase phase, moveCount
reset timing, spawn scope, runtime spawn scope, active
retest) were not run this round per the gate: they proceed
only if the prior form survives or is ambiguous. The 0–3
monster form is neither — it is falsified in both counter
mappings on current cadence. Standing `draw % idleBase`
remains. This does not falsify the documented missile form
(round 11 missile spawn draw stands) or the documented
monster reduction itself; it falsifies the assumed shared
0–3 mechanism as modeled here.

Kept: experiment record comment at the spawn draw, constant
audit + clean-room source log updated. No behavior change,
no new tests.

## Verification

- Suite **191/191** (core 144, vanilla 34, ext 8, tools 5),
  manual kotlinc + JUnit Platform Console, TMPDIR in
  workspace. Gradle test remains laptop/CI leg.
- **E1M1 hash unchanged** `5eefbb22…` tic 1244, HP 100,
  kills 5/17, levelComplete, replay match (final code is
  behavior-identical to baseline; ladder identical).
- Final ladder identical to baseline all 32 rungs: FULL
  deaths 739/253/1659/604/922/1817/473/510, eight-death
  **6977**; WAKE/PLAYER_ONLY identical.
- Report this file; QA
  `docs/qa/runs/2026-12-15_d5round22.json`. No
  WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. The cleanest documented-phase
candidate falsified in both mappings; spawn phase under the
standing form is not proven right, only less wrong on WAKE
evidence than 0–3.

Next impact order (research candidates 2–7, each one
variable, WAKE-judged, PLAYER_ONLY identical): reaction
decrement cadence (current: per tic; test per Chase call),
first-Chase phase (current: immediate on see-state entry;
test after first chase interval), moveCount reset timing,
level-load spawn scope under standing form, runtime spawn
scope, active retest. License/CI/handbooks + laptop/device
legs remain Glenn calls/legs.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
