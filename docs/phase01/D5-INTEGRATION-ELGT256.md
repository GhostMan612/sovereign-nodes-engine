# D5 integration — el-gt256-player kept (Glenn, 18 Dec 2026)

Glenn decision: "Yes, choose best. Make best choices", then fresh
go-ahead past the execution-risk flag naming fetch/checkout PR #11,
integrate el-gt256, shell/build/test/git/Drive, then 3 rounds.
Phoenix call: integrate el-gt256-player as keep-candidate.
Integrated into production `Simulator.kt` on PR #11 head `0eb6479`
(engine `401b33b` d3far256+jhnonproj). Corpus remains
**0/8 — demo-sync NOT claimed.** New FULL ladder **10091**
(was 9845, +246).

## What changed (1 scoped form, clean-room original code)

**el-gt256-player** (attack execution in `updateMonster`): when a
pending monster attack executes against the player
(`targetId == -2`) at horizontal distance > 256 units, line of
sight is rechecked at execution (monster eye `height-8` to player
`+41`, same geometry as decision-time `lineOfSight`); if blocked,
the attack does not fire. Near attacks and monster-target attacks
keep decision-time sight only. Recovery/cooldown/justAttacked
handling is unchanged whether blocked or not.

## Verification (explicit demo run, integrated build)

FULL deaths 9845-baseline → integrated, zero death regression:
E1M6 739→**798**, E2M4 253→253, E3M9 2091→2091, E4M6 604→**626**,
MAP03 922→922, MAP10 4253→**4409**, MAP22 473→**482**,
MAP23 510→510. **FULL 9845 → 10091 (+246)**, k64/s151/st390/i86,
reproducing the Round 37 lane candidate exactly.

PLAYER_ONLY and WAKE byte-identical to the 9845 baseline
(md5 33ece826 / c4f7db50). E1M1 walk anchor `5eefbb22…` unchanged.
Suite and eyes results recorded in the QA json for this run.

## Accepted regression cells (census, round 37 — caveat stands)

6 cells: E1M6 items 17→14, E3M9 sectors 31→30, MAP10 sectors
29→23 / stuck 93→207 / items 9→6, MAP22 stuck 1→20. Census
(round 37) judged this stream-fragile: MAP10 gain owned by one
blocked exec (t782 Chaingunner hitscan dist488, first-damage
782→1042), threshold peak one step wide (224/288 both lose MAP10).
Strict survivor rule and census-justified bar were NOT met; keep
is Glenn's explicit call on the principled exec-LOS recheck,
same procedure as d3far256+jhnonproj. Recorded honestly so a
later falsification can revert with full context.

## Rollback

Revert this integration commit; baseline returns to FULL 9845.
