# D5 Round 24 — MoveCount Reset Timing + Spawn Scope (15 Dec 2026)

Glenn authorized 15 Dec 2026 16:16 CST "Continue D5 round 24:
moveCount + spawn scope". Single-builder. Clean-room
documentation/black-box only; no Doom/Boom/MBF/OPL source
consulted. Research basis:
`spawn-chase-cadence-research-2026-12-15.md` (workspace),
candidates 4–5. Freedoom 0.13.0 workspace-only, SHA-256 verified
(`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no WAD/demo
data committed.

Baseline reproduced identical to round 23 final on all 32
rungs before edits: FULL deaths 739/253/1659/604/922/1817/
473/510, eight-death total 6977; WAKE kills 40 / sectors 163 /
stuck 1490 / items 95, contact 138/100/66/111/369/259/457/365;
PLAYER_ONLY sectors 198, stuck 1004, items 70; E1M1
`5eefbb22…` tic 1244 HP 100. One variable per ladder run,
falsification rule throughout (mixed WAKE reverts even if
FULL rises), PLAYER_ONLY identical in every run.

## Why

Research candidate 4: documented step-counter (moveCount)
resets are (i) first successful step after waking and (ii)
after the zero-crossing attack check. Undocumented: whether
direction re-choice also draws a fresh 0–15, whether the
zero-crossing reset draw happens when no attack check ran,
and whether direction persistence and attack timing share
one counter or two (the engine currently has two: the
documented `stepCounter` and a round-8 direction-hold
`moveCount`, each drawing 0–15 independently). Candidate 5:
whether non-monster map things consume a spawn draw at level
load (round 13 falsified scope expansion at the old baseline;
retested here under the standing form at the current one).

## Experiments

1. **Shared counter, no direction re-choice draw — reverted,
   mixed WAKE.** Fresh direction hold set from `stepCounter`
   (`coerceAtLeast(0)`) instead of an independent 0–15 draw.
   PLAYER_ONLY/WEAPON identical. WAKE kills 40→52, sectors
   163→164, stuck 1490→1468, but items 95→93 and contact
   later on MAP10 (259→555), E1M6 (138→143), E4M6
   (111→118), MAP23 (365→410). FULL 6977→3864 (deaths
   451/158/344/321/968/592/552/478). Mixed WAKE + FULL
   collapse. **Reverted;** independent direction-hold draw
   stands.
2. **Zero-crossing reset only when the attack check ran —
   reverted, mixed WAKE.** Counter at zero with a successful
   step but no decision step (reaction/justAttacked/cooldown/
   WAKE suppression) goes to −1 with no draw instead of
   re-rolling 0–15. PLAYER_ONLY/WEAPON identical. WAKE kills
   40→48, sectors 163→167, contact earlier on MAP10
   (259→225), but stuck 1490→2606, items 95→86, contact
   later on MAP22 (457→497) and MAP23 (365→412). FULL
   6977→4430 (deaths 487/186/361/896/804/724/518/454).
   Mixed WAKE + FULL collapse. **Reverted;** zero-crossing
   reset on any successful step stands.
3. **Spawn scope, every spawned map thing — reverted, mixed
   WAKE.** One playsim byte draw for every non-monster spawned
   thing (items, decor, barrels, undefined types), in map
   thing order interleaved with monster draws; skill-filtered
   and player-start things still excluded. PLAYER_ONLY
   identical; WEAPON kills 18→22 but items 79→75, sectors
   187→186. WAKE kills 40→51, sectors 163→187, contact
   earlier/equal on 5/8, but stuck 1490→1956, items 95→89,
   contact later on MAP10 (259→311), MAP22 (457→514), MAP23
   (365→457). FULL 6977→4373 (deaths
   522/165/560/329/859/931/460/547). Mixed WAKE + FULL
   collapse. **Reverted.**
4. **Spawn scope, defined things only — reverted, mixed
   WAKE.** Sub-variant A of candidate 5: draw only when the
   thing has a registry definition (base-duration proxy),
   undefined types excluded. PLAYER_ONLY identical. WAKE
   kills 40→49, stuck 1490→1411, items 95→96, but sectors
   163→146 and contact later on MAP10 (259→546), MAP22
   (457→504), E1M6/E4M6. FULL 6977→4157 (deaths
   399/220/775/695/665/393/523/487). Mixed WAKE + FULL
   collapse. **Reverted;** monster-only spawn draw stands.

Sequential candidates beyond this round's scope (runtime
spawn scope, active retest) were not run: both named
candidates falsified in every tested form, and the active
retest remains gated on a surviving phase/cadence change.

Kept: experiment record comments at the spawn-draw and
direction-hold sites, constant audit + clean-room source log
updated. No behavior change, no new tests.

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
  `docs/qa/runs/2026-12-15_d5round24.json`. No
  WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Neither undocumented reset/scope
alternative survives: independent direction-hold draw,
zero-crossing reset on any successful step, and monster-only
spawn scope are not proven right, only less wrong on demo
evidence than the alternatives as modeled. WAKE kills/sectors
gains under spawn scope (51/187) recorded as signal, not
kept (mixed stuck/items/contact, FULL collapse).

Next impact order (research candidates 6–7, each one
variable, WAKE-judged, PLAYER_ONLY identical): runtime spawn
scope (one draw per blood/puff/fog/drop/flame/soul spawn,
placement variants), active retest on surviving phase.
License/CI/handbooks + laptop/device legs remain Glenn
calls/legs.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
