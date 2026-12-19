# D5 Round 38 — Round 1 of 3 on 10091 baseline — 18 Dec 2026

Baseline PR #11 head `21ae094` (el-gt256-player integrated: block
player-target monster attack exec if dist>256u and LOS false at
execution), corpus 0/8 (never demo-sync), FULL
798/253/2091/626/922/4409/482/510 = 10091, k64/s151/st390/i86,
PLAYER_ONLY 199/932/77, WAKE 40/165/1475/96, anchor 5eefbb22,
suite 209/209 (unchanged; nothing integrated). Accepted cells:
E1M6 items14, E3M9 sectors30, MAP10 sectors23/stuck207/items6,
MAP22 stuck20. Parallel-4 JVMs, FULL-first, composable `-Dlane.exp`
selector Simulator from in-tree source; clean-room Route B, no Doom
source consulted. Base repro exact: FULL md5 `dfb80475`,
PLAYER_ONLY `33ece826`, WAKE `c4f7db50`, all byte-identical to
round 37's el-gt256-player logs; `el-none` (integrated gate off)
byte-identical to old 9845 base (`c0b6057e`). Census
lazy/non-mutating, frozen at first death.

**Zero strict survivors. One death-positive candidate with zero
death regression — lkstephitscan 10760 (+669) — that is NOT
census-justified under the mandate bar (11 reg cells, WAKE mixed)
— nothing integrated, docs only.** 35 forms FULL, 4 rung runs,
8 census, 6 eyes.

## Bracket retest alone on 10091

- **lkstephitscan 10760** (hitscan-kind monsters update lastKnown
  only on chase step, not per tic): deaths
  798/253/**2730**/626/**952**/4409/482/510, zero death regression,
  k57/s135/st411/i83, 11 reg cells. E2M4/E4M6/MAP10/MAP23 rows
  byte-identical to base. See candidate section.
- **lkstepproj 10356**: identical to round 37 cross (MAP10 4762,
  E1M6 death −88, 13 cells). Sign unchanged post-integration.
- **halfmz 10091**: scored-identical every cell (hash differs 7/8
  maps). Inert at scored level; cross with candidate also
  scored-identical to candidate alone.
- hsstrict 9939 (E1M6 −112, E2M4 −40), react9 9783 (MAP03 −308),
  thrpertic/thrperticproj 9797 byte-identical each other
  (E3M9 −240, E4M6 −54), nostep 7875 / nosteplight 7861,
  lk-meleekind 9259 (MAP10 −832). All falsified again on new
  baseline; no sign flips vs rounds 35–37.

## Execlos neighbourhood (delta vs integrated gt256-player)

- Threshold: gt128/gt192/gt224 = 9809 (MAP10 4127), gt288/gt384 =
  9313 (MAP10 3631), gt512 = 9857. The 256 peak is confirmed from
  both sides on the integrated baseline — one threshold wide.
- el-all (all kind/target/dist) 9809; el-gt256-alltgt deaths
  identical, 2 reg cells (MAP22 sectors/items); el-melee =
  el-none 9845 (melee scope loses the whole gain); el-hs 9297,
  el-missile 9873 (E1M6 +26 but E4M6 −83, MAP10 −156) — gain
  still needs both kinds at gt256.
- el-top (gt256 player, target z+56) 10141 and el-all-top 10141:
  MAP03 +112 but E1M6 death −62. Death-positive, death-regressing.
- el-volley / el-volley-gt256p byte-identical to base (inert,
  third confirmation). el-windup 8662 / el-windup-gt256p 9036
  falsified (MAP10 collapse).

## Candidate decomposition + census (lkstephitscan)

Decomposition: player-target scope byte-identical to all-scope
(lkstephitscanp = candidate); monster-target scope byte-identical
to base (inert); lkstepall 9840 keeps E3M9/MAP03 gains but
projectile deferral costs E1M6 −88 / MAP10 −832; lkstepcharge
deaths identical, 1 item cell; cross lkstephitscan+lkstepproj
11025 but E1M6 death −88 (16 cells).

Rungs: PLAYER_ONLY byte-identical to base. WAKE **not** identical:
k48/s187/st1357/i86 vs base 40/165/1475/96 — kills/sectors/stuck
better, items −10, mixed per-map (E3M9 sectors 10→39, E4M6 stuck
31→173). Fails strict-survivor rung identity.

Census (frozen at death; ledgers in census/): mechanism volume is
robust, unlike gt256's 1-exec needle — LKDEFER (hitscan monster
sees target on a non-step tic) counts 1341 E1M6 / 2340 E3M9 /
1365 MAP03 in base. Blocked execs unchanged E1M6 (2, same tics),
E3M9 0 both, MAP03 0→1. First divergence: MAP03 t573 (nearest
awake 150→155; event stream diverges t602), E3M9 t1990 (rng state
192→191; t1999 zombieman pellet lateral 1→123, hit→miss, ~92 tics
before base death 2091). E1M6 tic lines identical to death 798 —
its reg cells (kills/sectors/items) are post-death full-run
divergence, zero death gain. Regs are not only gained-window
stuck: E3M9 sectors 30→18 / kills 9→6 despite +639 survival,
E1M6/MAP22 regs with no death gain. **Not census-justified;
candidate recorded for Glenn keep-call or round-39 decomposition**
(e.g. deferral cadence variants, hitscan subtype scope), not
auto-integrated.

## Eyes (verified read)

Base MAP10 and candidate MAP10 contact sheets byte-identical
(sha256 d272bf3f…, 29 captures/15 stuck, death4409 stuck207) —
candidate does not touch MAP10. Base E1M6 85/10 death798;
candidate E1M6 83/8 death798, E4M6 70/4 death626, MAP22 60/2
death482. All match FULL rows; no visual anomaly.

## Next round recommendation

Round 39: decompose lkstephitscan further (cadence: defer to
stepCounter-zero only; subtype: chaingunner vs zombieman/shotgun;
distance scope) hunting a variant that keeps E3M9/MAP03 gains
without E1M6/MAP22/E3M9-sector regs and WAKE item loss; plus
el-top MAP03 mechanism check. If no variant cleans up, candidate
goes to Glenn as keep-call like gt256.

## RSI

- Learned: bracket retest on a moved baseline is not redundant —
  lkstephitscan (untested alone since r35 inventory) is the first
  zero-death-regression +669 on 10091, and its census volume
  (thousands of deferrals) separates it from stream-needle forms,
  yet regs/WAKE still block auto-integrate.
- Friction: FULL slot ~3 min under cell CPU cap; 35 forms +
  4 rungs + 8 census + 6 eyes ≈ 45 min wall.
- One bounded revision: decomposition forms (target-scope p/m)
  added same-round for any zero-death-regression candidate before
  census — separated player/monster scope in 2 runs. Metric:
  survivors 0, candidates 1 (not justified), inert 4 (halfmz
  scored, volley ×2, lkstephitscanm), unsupported 0.
  Builder≠reviewer.
