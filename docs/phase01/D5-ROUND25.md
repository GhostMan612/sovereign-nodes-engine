# D5 Round 25 — Runtime Spawn Scope (15 Dec 2026)

Glenn authorized 15 Dec 2026 16:51 CST "Continue D5 round 25:
runtime spawn scope". Single-builder. Clean-room
documentation/black-box only; no Doom/Boom/MBF/OPL source
consulted. Research basis:
`spawn-chase-cadence-research-2026-12-15.md` (workspace),
candidate 6. Freedoom 0.13.0 workspace-only, SHA-256 verified
(`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no WAD/demo
data committed.

Baseline reproduced identical to round 24 final on all 32
rungs before edits: FULL deaths 739/253/1659/604/922/1817/
473/510, eight-death total 6977; WAKE kills 40 / sectors 163 /
stuck 1490 / items 95, contact 138/100/66/111/369/259/457/365;
PLAYER_ONLY sectors 198, stuck 1004, items 70; E1M1
`5eefbb22…` tic 1244 HP 100. One variable per ladder run,
falsification rule throughout (mixed WAKE reverts even if
FULL rises), PLAYER_ONLY identical in every run.

## Why

Research candidate 6: if spawn initial-state shortening is
generic to spawning (documented for missiles, DoomWiki
revenant prose; monster reduction documented, form assumed),
then every runtime spawn — blood, puff, teleport fog, dropped
item, arch-vile flame, pain soul, boss-spawned monster —
consumes exactly one playsim draw at its spawn moment.
Scope and blood/puff placement relative to damage/pain rolls
are undocumented in allowed sources; all forms below are
labeled assumed. Existing missile spawn draw (round 11,
kept) and revenant smoke draw (round 12, kept) were left
as-is so nothing double-draws. Player damage excluded
(round 20 precedent). Resurrection/respawn excluded (not in
candidate 6's list).

## Experiments

1. **Non-blood runtime spawns only — reverted, mixed WAKE.**
   One draw per `spawnMonster` runtime spawn (pain soul,
   pain-death souls, Icon boss spawn, director/split/
   summoner), dropped item, non-silent teleport fog (one
   per teleport, assumed), and arch-vile flame execution.
   PLAYER_ONLY identical. WAKE kills 40→41 but sectors
   163→150, stuck 1490→1703, items 95→80, contact later
   MAP10 (259→265) and MAP22 (457→465). FULL 6977→5070
   (deaths 369/253/858/353/922/1332/473/510). Mixed WAKE +
   FULL collapse. **Reverted.**
2. **Blood+puff N=1, after pain/kill — reverted, mixed
   WAKE.** One draw per damaging hit on a monster (after
   pain roll; killing hit before kill side effects; inert
   rungs still draw), puff for inanimate hits, player/
   monster hitscan misses, and projectile wall impacts.
   Round 20 tested blood N=1 alone and puff parity only at
   N=3; this is the combined N=1 form. PLAYER_ONLY
   identical. WAKE kills 40→48, sectors 163→171, but stuck
   1490→1562, items 95→93, contact later E1M6 (138→247)
   and MAP22 (457→465), earlier MAP10 (259→253). FULL
   6977→4082 (deaths 667/223/482/567/889/336/462/456).
   Mixed WAKE + FULL collapse. **Reverted.**
3. **Full runtime scope (1+2) — reverted, mixed WAKE.**
   Every runtime spawn in candidate 6 exactly one draw,
   blood/puff after pain. PLAYER_ONLY identical. WAKE
   kills 40→41 but sectors 163→150, stuck 1490→1711, items
   95→93, contact later on 5/8. FULL 6977→4167 (deaths
   424/223/776/388/889/430/581/456). Mixed WAKE + FULL
   collapse. **Reverted.**
4. **Full scope, blood/puff before pain/kill — reverted,
   mixed WAKE.** Placement variant: blood/puff draw at
   `damageThing` entry (before pain roll and kill side
   effects; damage dice already rolled by caller), miss/
   wall puff and non-blood spawns unchanged from exp 3.
   PLAYER_ONLY identical. Best WAKE aggregate of the round
   (kills 40→49, sectors 163→182, items 95→101, contact
   earlier MAP10 259→222) but stuck 1490→1533 and contact
   later E1M6 (138→143) and MAP22 (457→464). FULL
   6977→4136 (deaths 486/152/761/356/889/459/581/452).
   Mixed WAKE + FULL collapse. **Reverted.**

Sequential candidate 7 (active retest) not run: it is gated
on a surviving phase/cadence change, and no runtime-scope
form survived. No wider placement/count search per
falsification rule.

Kept: experiment record comment at the round 19/20 draw
site, constant audit + clean-room source log updated. No
behavior change, no new tests.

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
  `docs/qa/runs/2026-12-15_d5round25.json`. No
  WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Generic runtime spawn draws are
not confirmed in any tested scope or placement; the
documented missile shortening itself is not falsified, only
the assumed generalization to all runtime spawns as modeled.
Exp 4's WAKE aggregate (kills 49 / sectors 182 / items 101)
recorded as signal, not kept (mixed stuck/contact, FULL
collapse).

Next impact order: research candidate list 1–6 is now
exhausted with no surviving phase/cadence/scope change;
active retest (candidate 7) remains gated on a surviving
phase. Remaining levers need new documentation or a new
isolation angle (e.g. per-demo first-divergence trace
against use/switch events, or steering bend with a
longer-lived corpus). License/CI/handbooks + laptop/device
legs remain Glenn calls/legs.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
