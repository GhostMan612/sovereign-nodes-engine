# D5 Round 34 — Round 3 (final) of Glenn 3-round mandate — 17 Dec 2026

Baseline PR11 2faa872 (docs only; engine cc7c979), corpus 0/8, ladder
FULL 6977, PLAYER 199/932/77, WAKE 40/165/1475/96.
Parallel-4 isolated clones `~/workspace/d5-r34-round3/cloneA-D`, unified
`-Dlane.exp` selector (Simulator md5 884b7f10… all clones), 768m SerialGC
compile, 256m runs, 384m eyes. Clean-room Route B, own Simulator only,
no Doom source read. Recovery: previous round-3 agent died restart-drain
after census + 40/73 FULL forms; this run resumed the remaining 33 forms
(kb1024 onward) + 8 disjoint crosses, no completed form re-run.
**Zero strict survivors. Nothing integrated.**
Strict rule: PLAYER/WAKE non-regress + FULL per-demo no death regression
+ no submetric (kills/sectors/items down, stuck up) regression cells.
81 FULL forms (base + 72 candidate-family + 8 crosses overlap-counted in
the 81) + 6 census runs + 3 eyes. Full table: reports/full-table.md.

## 1. Stuck census (gained window) — the decisive measurement
Per-tic census (CensusMain, base/candidate FULL + PLAYER_ONLY, MAP10
DEMO2 + E3M9 DEMO3; census-analysis.txt, census-*.tsv/log):
- MAP10: candidate stuck 93 = 35 at/before base death 1817 (base 33,
  +2 from pre-window path divergence) + **58 in gained window
  (1817,4253]** + 0 after. Gained-window segments: 2158+3, 2284+3,
  2481+3, 2722+17 (sector 9, hp61) + 45 small-segment tics.
  PLAYER_ONLY stuck in same window = 72 — the demo input itself is
  stuck more than the candidate is; candidate stuck is survival-
  exposed demo-intrinsic stuck, not a movement defect.
- E3M9: candidate stuck 131, **all 131 at/before base death 1659,
  gained window (1659,2091] = 0**. The +6 vs base 125 accrues on the
  diverged pre-death path (segments 1117+7, 1140+9, 1344+4 replacing
  base 1084+18, 1145+4). E3M9 stuck is path-divergence, not survival.
- First divergence base-vs-candidate: MAP10 pos tic1031, hp tic1045
  (candidate avoids damage 67→79); E3M9 hp tic979 (43 vs 46), pos 1004.

## 2. Player displacement / knockback on candidate (all falsified)
Knockback thrust on damagePlayer (FULL-only by construction):
kb512 7057, kb1024 6955, kb2048 6319, kb4096=kbcap8 7538, kbflat4 4930,
kbnonproj 6253, kbproj 7394, kbmelee 8073 (best, still 15 reg cells),
kbfar 7337, kbprearmor 6745. Every scale/scope: multiple death
regressions. Any player displacement cascades worse than chase geometry.
Friction/thrust rounding: fricaway/fricroundaway/frictrunc leave E3M9
no-death but stuck 499–601 (player path degraded); fricbefore 4360;
thrust1984 3577, thrust2112 4507; thrustround 10274 is inflated
(E3M9 no death 5725) with MAP10 death regress 1817→1048 + E3M9
stuck125→594 — falsified; thrusttrunc 6650 stuck601.
Slide: slideaxisorder 9424, slidefirstline 8296, slidehalf 4779,
slidedouble 5545, slidekeepmom 4047 — all falsified, death regressions.
Inert (= candidate exact, md5 c0b6057e): momcap24/28/32, use56, use72,
pickupz32, pickupz64, pickupfirst. pickupr17 = candidate + items82;
pickupr15 adds E1M6 items reg; pickupsq/pickupsqle 8248 (MAP10 2656).

## 3. Denominator gate tuning 224–288 / rounding / caps
far224 = far240 = far256 = far272 = candidate exact (9845, 2 cells);
far288 7409, MAP10 gain lost whole (4253→1817), 1 cell — cliff is
(272,288], tighter than round-2's (256,320]. Slope-AND 16/24/48 =
candidate; orslope48 candidate deaths (k55/i84), orslope16/24 9590
(MAP10 k7→6, st89). Round-to-nearest denominator 9781, E4M6 death
regress 604→540. Speed scope: spd≤10/spd≤15 = candidate, spd>10 7409
(gain is slow-projectile only). Caps: cap64/cap96 = candidate,
cap40 8988 (MAP10 3396, st85), cap24 8988 + kills reg.
Monster momentum rounding momroundm=mommulm 8759 (MAP10 3167, st79).
No gate value trades gain for stuck repair; plateau 224–272 is exact.

## 4. Candidate × disjoint brackets
lkstepproj 9985 (MAP10 4391, E1M6 741; 6 reg: E1M6 k/s/i, E3M9 k/st,
MAP10 st94); lkstephitscan 9952 (E3M9 2730, MAP03 1051; 8 reg);
lkstepcharge/thrperticcharge inert; thrpertichitscan 8756 (st85),
thrperticproj 9541 (E4M6 death regress). nostep family falsified
(6761–7861, death regressions); spawnz/spawnzall 9601 (E1M6 death
739→495), spawnznonmon candidate deaths + item regs; deduplast 7353
(MAP10 death regress).
Crosses: cap40+lkstephitscan **10708** (E3M9 2729, MAP10 4288; 8 reg),
cap40+lkstepproj **10112** (MAP10 4518, highest MAP10 death seen;
6 reg), orslope16+lkstepproj 9263, lkstepproj+momroundm 8761 (st79),
lkstepproj+thrpertichitscan 8758 (st85), lkstepproj+pickupsq 8250
(st66), far288/spdgt10+lkstepproj 7411 (MAP10 gain still lost).
lk-step crosses raise death totals but never repair E1M6/E3M9 cells.

## Eyes (verified read)
- candidate MAP10 DEMO2 --eyes-every 350: 31 captures/12 stuck,
  deathTic4253 st93 = FULL row; stuck frames wall/liquid/monster-
  adjacent (2273 liquid, 2839 arachnotron-adjacent, 3564/3898 wall),
  death frame 4253, respawn continuation; no visual anomaly.
- candidate E3M9 DEMO3 --eyes-every 350: 29/8, deathTic2091 st131;
  stuck frames 1269/1344 in diverged-path area, death frame normal.
- base MAP10: 27/13, deathTic1817 st33 = FULL row.
Capture non-mutating (rows match FULL logs).

## Verdict / keep candidate
No strict survivor in round 3; no integration. Keep candidate
unchanged: **d3far256+jhnonproj** FULL 9845 (+2868), zero death
regression, PLAYER/WAKE byte-identical (round 2), 2 stuck cells —
now census-proven: MAP10 +60 is 58 gained-window demo-intrinsic
(PLAYER_ONLY pays 72 there) + 2 divergence; E3M9 +6 is pre-death
path divergence, 0 in gained window.
Brackets: cap40+lkstephitscan 10708/8reg, cap40+lkstepproj 10112/6reg,
lkstepproj 9985/6reg, d3far256 alone 9413/1reg, far288+jhnonproj
7409/1reg. Glenn call (see FINAL consolidated): integrate candidate
accepting stuck cells, change stuck metric semantics, or screen a
new lever class. Displacement, chase, gate, and scope classes are
now all closed on candidate.

## RSI
- Learned: census splits the 2 stuck cells into different causes
  (survival-exposed vs path-divergence) — one metric, two mechanisms;
  knockback/displacement is the most destructive class yet (best
  8073/15reg); gate plateau exact 224–272, cliff (272,288].
- Friction: restart-drain killed prior agent at 40/73; resume via
  skip-existing logs cost zero re-runs; VM load ~1 FULL/min.
- One bounded revision: future rounds census first, screen second —
  metric-cause split before lever screening. Metric: survivors 0,
  brackets 5, unsupported 0, re-runs 0. Builder≠reviewer.
