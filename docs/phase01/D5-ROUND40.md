# D5 Round 40 — el-top44 integrated (10158) + hunt on new baseline — 18 Dec 2026

Baseline PR #11 head `9300917` (round 39 docs; engine `21ae094`).
Corpus 0/8 — demo-sync NOT claimed. Clean-room Route B, no Doom
source consulted. Parallel-4 JVMs, FULL-first, `-Dlane.exp`
selector; census lazy/non-mutating, frozen at death.

## Integration: el-top44 (round 39 strict survivor)

Production `Simulator.kt`, attack execution in `updateMonster`:
exec-LOS target point of the integrated el-gt256-player gate
raised z+41 → z+44 (one constant + comment; reversible single
commit, rollback = revert, z back to 41).

Verification on the integrated build, explicit demo run:
- FULL 798/253/2091/626/**989**/4409/482/510 = **10158** (+67,
  MAP03 only), k64/s155/st390/i90, md5 `b521150e` byte-identical
  to round 39 lane el-top44. Zero death regression, zero reg
  cells — nothing to accept.
- PLAYER_ONLY `33ece826` / WAKE `c4f7db50` byte-identical to the
  10091 baseline. Selector el-top41 reproduces old base
  `dfb80475` exactly (rollback proof).
- Suite **209/209** (200 core/vanilla/ext + 9 tools-wad, manual
  kotlinc+JUnit launcher). E1M1 anchor walk tic1244 HP100
  kills5/17 stateSha256 `5eefbb22…` unchanged, replay match.
- Census (round 39): MAP03 identical to t478, one zombie exec
  dist466 LOS true@z41→false@z44 blocked; E1M6 census
  byte-identical. Caveat stands: single-exec needle, sign stable
  z44–48, cleanliness z44–45 (el-top45 identical rows here too).
- Eyes: base vs lk-sg MAP10 contact sheets byte-identical
  (d272bf3f…, 29/15, death4409); E1M6 base 85/10 death798,
  lk-sg 89/14 death798 (post-death divergence), E4M6 70/4,
  MAP22 62/4. No visual anomaly.

## Hunt on 10158 (23 FULL forms, 4 rungs, 4 census, 6 eyes)

**Zero new strict survivors. Best candidate lk-sg 10797 (+639),
6 cells, WAKE-blocked — Glenn keep-call.**

- lk-sg (shotgun-only step-cadence lastKnown deferral) 10797,
  deaths 798/253/**2730**/626/989/4409/482/510, zero death
  regression, cells E1M6 sectors11→7/items14→12, E3M9
  kills9→6/sectors30→18/stuck131→152/items17→16.
  lk-sg+lk-gt512 identical deaths/cells (E1M6 sectors8);
  lk-sg+halfmz scored-identical; el-top46+lk-sg 10823, 5 cells.
  Census: E1M6 tic lines identical to base through death 798
  (regs post-death); E3M9 at base death 2091 sect8/kills4 both
  sides (sector/kill regs post-death/survival artifacts, stuck
  accrues over +639). PLAYER_ONLY byte-identical; WAKE
  k44/s186/st1331/i89 vs 40/165/1475/96 — kills/sectors/stuck
  better, items −7 mixed. Below auto-integrate bar.
- lkstephitscan 10671 / lk-zom 10032 / lk-le512 10032: MAP03
  death 989→863 — zombie/le512 MAP03 mechanism now conflicts
  with integrated z44 (same window, mutually exclusive).
  lk-cad2 10145 MAP03 −13. lkstepproj 10423 (MAP10 +353,
  E1M6 death −88); lk-sg+lk-gt512+lkstepproj 11062, E1M6 −88,
  17 cells. halfmz scored-identical to base.
- Exec-gate neighbourhood at z44: el-top46/48 10184 (+26 E1M6,
  2 cells stuck/items); el-gt192/el-all/el-gt256-alltgt deaths
  identical to base with 2/7/2 cells; el-gt320 9380 (MAP10
  collapse — gt256 peak still one step wide on the high side).
- Bracket: lkstepcharge deaths identical, 3 cells; thrpertic
  9864, react9 9783 falsified again.
- Selector note: `lk-meleekind` token aliases to lkstephitscan
  in the r39/r40 selector (unknown lk-* scope token matches all
  hitscan) — excluded from forms, not a result.

## Next Glenn call

1. lk-sg keep-call: integrate shotgun-only lastKnown deferral
   (+639, 6 post-death-artifact cells, WAKE items −7) like
   gt256/d3far256, or leave at 10158.
2. el-top46 delta (+26, 2 cells) as a second keep-call, alone
   or stacked with lk-sg (10823, 5 cells).
3. Continue rounds on 10158 hunting WAKE-clean levers.

## RSI

- Learned: integrating a strict survivor moved the MAP03 window
  ownership — zombie-side lk forms flipped from +30 to −126
  death; bracket signs must be retested after every integration,
  and subtype decomposition is what made that readable.
- Friction: one runtime restart mid-batch; batch skip-completed
  recovered 8/12 forms, 4 rerun. FULL slot ~160 s.
- One bounded revision: unknown lk-* tokens must fail closed in
  the selector (lk-meleekind alias caught by md5 equality).
  Metric: integrated +67 zero cells, survivors 0 new, candidate
  1 WAKE-blocked. Builder≠reviewer.
