# D5 Round 23 — Reaction Cadence + First-Chase Phase (15 Dec 2026)

Glenn authorized 15 Dec 2026 14:44 CST "Continue D5 round 23:
reaction + first-Chase phase". Single-builder. Clean-room
documentation/black-box only; no Doom/Boom/MBF/OPL source
consulted. Research basis:
`spawn-chase-cadence-research-2026-12-15.md` (workspace),
candidates 2–3. Freedoom 0.13.0 workspace-only, SHA-256 verified
(`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no WAD/demo
data committed.

Baseline reproduced identical to round 22 final on all 32
rungs before edits: FULL deaths 739/253/1659/604/922/1817/
473/510, eight-death total 6977; WAKE kills 40 / sectors 163 /
stuck 1490 / items 95, contact 138/100/66/111/369/259/457/365;
PLAYER_ONLY sectors 198, stuck 1004, items 70; E1M1
`5eefbb22…` tic 1244 HP 100. One variable per ladder run,
falsification rule throughout (mixed WAKE reverts even if
FULL rises), PLAYER_ONLY must stay identical (it did, all runs).

## Why

Research: reaction time 8 is documented ("at least 8 tics",
zero on damage wake/Nightmare), Chase is called per walking
frame and documented counters (moveCount, threshold) decrement
per Chase call — but reaction's decrement cadence is
undocumented: per tic (first attack ≥8 tics after wake) vs
per Chase call (8 calls ≈ 16–32 tics by monster). First Chase
call phase is likewise undocumented: immediate on see-state
entry (current) vs after the first chase interval (2–4 tic
phase shift on every monster's whole Chase schedule).

## Experiments

1. **Reaction decrement per Chase call — reverted.** Removed
   the per-tic decrement in `updateMonster`; decrement once
   per chase step (`stepDue`), before the reaction gate.
   PLAYER_ONLY/WEAPON identical. WAKE identical on every
   aggregate (kills 40, sectors 163, stuck 1490, items 95,
   contact unchanged) — expected: the WAKE rung suppresses
   attack decisions, so it cannot judge reaction cadence.
   FULL 6977→5020 (deaths 406/253/761/604/906/1042/627/421):
   first attacks delayed by 8 Chase calls desync worse on
   5/8 demos. No WAKE support and FULL collapse. **Reverted;**
   per-tic decrement stands.
2. **First Chase delayed one interval, direct mapping —
   reverted, mixed WAKE.** `stepTics = chaseFrameTics` at
   wake (first step one interval after see-state entry
   instead of immediate). PLAYER_ONLY/WEAPON identical.
   WAKE kills 40→55, sectors 163→196, contact earlier/equal
   on 5/8 — but stuck 1490→2600, items 95→87. FULL
   6977→5708 (deaths 633/158/696/286/639/2233/559/504;
   MAP10 alone improved 1817→2233). Mixed WAKE + FULL
   collapse. **Reverted.**
3. **First Chase delayed, interval−1 mapping — reverted,
   mixed WAKE.** `stepTics = chaseFrameTics − 1` at wake,
   resolving the one-tic counter-mapping ambiguity (as in
   round 22). PLAYER_ONLY/WEAPON identical. WAKE sectors
   163→199, kills 40→46, stuck 1490→1455 — but items 95→87
   and contact later on MAP22 (457→538) and E1M6.
   FULL 6977→4009 (deaths 446/230/658/339/700/488/681/467).
   Mixed WAKE + FULL collapse. **Reverted.**

Sequential candidates beyond this round's scope (moveCount
reset timing, spawn scope, runtime spawn scope, active
retest) were not run: both named candidates falsified, and
the active retest was gated on a surviving phase change.

Kept: experiment record comment at the wake site, constant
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
  `docs/qa/runs/2026-12-15_d5round23.json`. No
  WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Neither undocumented cadence
alternative survives: per-tic reaction and immediate first
Chase are not proven right, only less wrong on demo evidence
than the alternatives as modeled. WAKE kills/sectors gains
under delayed first Chase (55/196, 46/199) recorded as
signal, not kept (mixed stuck/items/contact, FULL collapse).

Next impact order (research candidates 4–7, each one
variable, WAKE-judged, PLAYER_ONLY identical): moveCount
reset timing, level-load spawn scope under standing form,
runtime spawn scope, active retest. License/CI/handbooks +
laptop/device legs remain Glenn calls/legs.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
