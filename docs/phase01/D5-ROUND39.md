# D5 Round 39 — lkstephitscan decomposition + el-top z sweep — 18 Dec 2026

Baseline PR #11 head `929d7fd` (docs; engine `21ae094`
el-gt256-player integrated), corpus 0/8 (never demo-sync), FULL
798/253/2091/626/922/4409/482/510 = 10091, k64/s151/st390/i86,
PLAYER_ONLY 199/932/77, WAKE 40/165/1475/96, anchor 5eefbb22,
suite 209/209 (unchanged; nothing integrated this round).
Parallel-4 JVMs, FULL-first, composable `-Dlane.exp` selector
Simulator from in-tree source; clean-room Route B, no Doom source
consulted. Base repro exact: FULL md5 `dfb80475`, PLAYER_ONLY
`33ece826`, WAKE `c4f7db50`; lkstephitscan repro `9e1a780f`
(10760) byte-identical to round 38. Census lazy/non-mutating,
frozen at first death.

**One strict survivor: el-top44 (and el-top45, identical rows)
10158 (+67), zero reg cells, PLAYER/WAKE byte-identical,
census-justified — integration candidate for round 40.** lk
decomposition cleans lkstephitscan from 11 cells to 6
(lk-sg+lk-gt512, 10730) with post-death-artifact census, but WAKE
items −8 still blocks auto-integrate. 51 FULL forms, 9 rung runs,
7 census, 6 eyes.

## lkstephitscan decomposition (subtype/cadence/distance/scope)

Subtype (step-cadence lastKnown deferral, hitscan only):
- lk-cg (chaingunner only) byte-identical to base — inert.
  lk-zomsg = lk-nocg = lkstephitscan byte-identical (10760, 11
  cells): chaingunner contributes nothing.
- lk-sg (shotgun only) 10739 (+648, E3M9 +639/MAP03 +9), 7 cells:
  the E3M9 gain is shotgun-driven. lk-nozom = lk-sg byte-identical.
- lk-zom (zombieman only) 10121 (+30 MAP03), 6 cells; lk-nosg =
  lk-zom byte-identical.

Cadence (all hitscan):
- lk-cad2 (every 2nd tic) 10102 (+11), 3 cells; lk-cad8 10144
  but E1M6 death −287. lk-caddec 4636 / lk-caddecneg 7880 /
  lk-cadnever 4703 collapse (MAP10 271/3544/275 — chaingunner
  lastKnown freshness matters there once cadence drops below
  step). lk-cadmove 10760 same deaths, 14 cells (worse).

Distance scope (step cadence):
- lk-gt128 = lk-gt256 = candidate byte-identical; lk-le256
  byte-identical to base (inert). Deferral only bites beyond
  ~256u. lk-gt512 10730 (E3M9 gain kept, MAP03 gain lost),
  9 cells. lk-le512 10121 (+30), 4 cells.
- lk-sg+lk-gt512 10730, **6 cells** — cleanest lk form. Census:
  E1M6 regs post-death (identical to death 798); E3M9 sector/kill
  regs are post-death/survival artifacts (at base death 2091 both
  sect8/kills4); MAP22 regs eliminated. WAKE k42/s191/st1380/i88
  vs 40/165/1475/96, items −8 mixed — not auto-integratable.
- lk-sg+lk-le512 10100 (+9), 1 cell. lk-sg+lk-cad2 10091 deaths
  identical, 1 cell. lk-zom+lk-cad2 / lk-le512+lk-cad2 10102.

State scope: lk-pend/lk-cd/lk-react/lk-justhit/lk-thresh and
lkgoalhs (stale goal while seeing) all byte-identical to base —
inert. The deferral mechanism is purely subtype+distance.

## el-top z sweep (exec-LOS target z offset, gt256 player gate)

- el-top42/43 byte-identical to base (inert). **el-top44/45
  10158 (+67 MAP03 922→989), zero reg cells, k64/s155/st390/i90,
  PLAYER_ONLY/WAKE byte-identical — strict survivors.**
- el-top46/48 10184 (+93, E1M6 +26/MAP03 +67), 2 cells
  (E1M6 stuck4→5, items14→13). el-top50 10096 (E1M6 death −62),
  el-top52 10141, el-top56 (r38 el-top) 10141, el-top64 9352:
  death regression returns at z≥50.
- el-top-gt384 9363 / el-top-gt512 9785 / el-top-hs 9409 /
  el-top-missile 9788 all death-regressing: z44 gain needs the
  gt256 both-kinds scope, same as the integrated gate.
- Census (reports/CENSUS.md): MAP03 stream identical to t478;
  one zombie exec dist466 LOS true@z41→false@z44, blocked;
  death +67 with kills/sectors/items all improving. E1M6 census
  byte-identical. Single-exec needle caveat stated; sign stable
  z44–48, cleanliness z44–45.

## Crosses

- el-top44+lk-sg+lk-gt512 10797 (+706), 6 cells (lk cells only;
  gains add exactly). el-top48+lk-sg+lk-gt512 10823, 6 cells.
- el-top44/48+lkstephitscan 10671/10697 (MAP03 death −59 vs base:
  lk MAP03 mechanism conflicts with top z). el-top44/48+lk-le512
  10032/10058 death-regressing MAP03 — lk-le512 MAP03 gain and
  el-top MAP03 gain are the same window, mutually exclusive.

## Eyes (verified read)

Base vs el-top44 MAP10 contact sheets byte-identical (sha256
d272bf3f…, 29 captures/15 stuck, death4409); E1M6 byte-identical
(04a9aa9c…, 85/10, death798). Candidate E4M6 70/4 death626,
MAP22 62/4 death482. All match FULL rows; no visual anomaly.

## Verdict / next

Round 40: integrate el-top44 into production Simulator.kt
(exec-LOS target z 41→44, reversible single commit) — strict
survivor, census-justified, zero cells to accept. Then hunt on
the 10158 baseline: lk-sg+lk-gt512 cross (already 10797/6 cells,
WAKE-blocked, Glenn keep-call), el-top46 delta, lkstepproj cross.
lkstephitscan family remains Glenn keep-call, not auto-integrated.

## RSI

- Learned: subtype decomposition separated the E3M9 shotgun
  mechanism from MAP03 zombie mechanism in 4 runs; distance scope
  (gt512) then removed MAP22/E1M6-kill cells. The el-top z sweep
  found a strict survivor hiding 3 units from the integrated
  constant — neighbourhood sweeps around integrated constants pay.
- Friction: FULL slot ~160 s under cell CPU cap; 51 forms + 9
  rungs + 7 census + 6 eyes ≈ 55 min wall.
- One bounded revision: census at-base-death-tic comparison
  (sect/kills at base death vs final) added to distinguish
  post-death artifacts from gained-window blocking. Metric:
  strict survivors 1 (first), candidates 1 WAKE-blocked, inert
  byte-identical 11. Builder≠reviewer.
