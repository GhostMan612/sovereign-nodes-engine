# D5 Round 41 — hunt on 10823 (lk-sg+el-top46 integrated) — 18 Dec 2026

Baseline PR #11 head `44744bc` (integration), FULL **10823**
deaths 824/253/2730/626/989/4409/482/510, k61/s144/st412/i95,
md5 `af8b8825`. PLAYER_ONLY `33ece826`, WAKE `aca19299`
k44/s186/st1331/i89. Corpus **0/8 — demo-sync NOT claimed.**
Clean-room Route B, no Doom source consulted. Resumed after
worker restart-drain: batch/census/eyes artifacts reused, not rerun.
21 FULL forms (forms-r41.txt), FULL-first, parallel-4.

## Verdict: zero strict survivors, nothing integrated

Best candidate **lkstepproj 11062 (+239)**, deaths
710/253/2730/626/989/4762/482/510, 13 reg cells. NOT
census-justified, NOT integrated:
- MAP10 +353 is a survival artifact: census damage/HP stream
  byte-identical in effect through t3797 (HP 100->1, same
  imp/chaingunner dealt totals 33/27/63); both sides sit at
  HP1 from t3797, death merely delayed 4409->4762 (same imp
  id320) while sectors 23->20, items 6->5, stuck 207->215.
- E1M6 death 824->710 is a real regression: HP stream identical
  to t545 (HP34), then diverges (base 627:34->25, 686, 727,
  790, 817, death824; lkstepproj 619:34->19, 703, death710
  shotgun id35), sectors 12->8, items 20->12.
Projectile-kind lastKnown step-gating trades a real E1M6 loss
for HP1 wandering on MAP10. Glenn call only if he wants it
despite that; Phoenix recommendation: no.

## Bracket (verified, full table reports/full-table.md)

- Byte-identical no-ops (md5 af8b8825, zero gain, not survivors):
  lk-sgcg, el-top47, el-top48, lk-sg+lk-gt256, lkgoalhs.
  z46-48 plateau confirmed; chaingunner scope adds nothing.
- el-top45 10797 (E1M6 824->798): z45 now below integrated
  window — peak is z46-48, cliff at 45.
- el-gt192/el-gt128/el-all 10823 deaths identical, 6/5/9 cells:
  widening exec gate below gt256 only costs cells.
- el-hs 10170 / el-missile 9799: kind-scoped exec gate falsified.
- lkstephitscan = lk-zomsg 10697 (MAP03 989->863): zombie scope
  still conflicts with integrated window. lk-zomcg 10058,
  lkstepall 9751, lk-sg+lk-le256 10184 (E3M9 2730->2091).
- Cadence extremes falsified hard: lk-sg+lk-caddec 6549,
  lk-sg+lk-cadnever 6053 (MAP10 collapse to ~271).
- nostep 7935 falsified again.

## Census / eyes (verified)

Base weak-map census E2M4/E4M6/MAP22/MAP23 + base/lkstepproj
E1M6/MAP10 (census/, analyze extracts census-r41-*-analyze.txt).
Eyes: base E1M6 84/9 death824, MAP10 29/15 death4409;
lkstepproj E1M6 87/12 death710, MAP10 30/16 death4762,
E4M6 70/4 death626, MAP22 62/4 death482. Logs match FULL rows;
no visual anomaly claimed beyond contact-sheet/log agreement
(contact sheets in Drive eyes/).

## Next

Round 42: decompose lkstepproj by projectile subtype/scope and
untried selector levers (charge/hitscan-target/goal/threshold/
reaction/halfmz/hsstrict, lk scope refinements, el gt320+).
Production unchanged; suite/anchor stand from integration
(209/209, 5eefbb22) — no production edit this round.
