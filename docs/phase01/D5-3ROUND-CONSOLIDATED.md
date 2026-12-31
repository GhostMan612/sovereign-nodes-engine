# D5 FINAL — Glenn 3-round mandate consolidated (Rounds 32+33+34) — 17 Dec 2026

Baseline throughout: PR11 engine cc7c979 (docs heads ed3269a → 2faa872),
corpus 0/8, ladder FULL 6977, PLAYER 199/932/77, WAKE 40/165/1475/96.
Strict survivor rule: PLAYER/WAKE non-regress + FULL per-demo zero death
regression + zero submetric regression cells. Clean-room Route B.
**Result: zero strict survivors in 3 rounds. Nothing integrated.
Corpus remains 0/8. Ladder remains 6977.**

## Round 1 — D5-32 crosses
dist3dm×jhcleargate 9590 exactly additive, 6 reg cells. Scope
decomposition (far-gate denominator + non-projectile justHit clear)
removed 4 cells and raised FULL: **candidate d3far256+jhnonproj 9845**
(deaths 739/253/2091/604/922/4253/473/510, k57/s144/st257/i81),
zero death regression, 2 stuck cells (E3M9 125→131, MAP10 33→93).
d3far256 alone 9413/1 cell. halfmz annihilates dist3dm MAP10 gain.

## Round 2 — D5-33 stuck repair
Candidate PLAYER/WAKE byte-identical to baseline verified
(md5 33ece826/c4f7db50). Chase geometry 20/20 falsified (≤6917).
thingradm1 8074 (st69, gain halved), lkstepmelee 9127 (st86),
lkstep 9949/7reg. jh decomposition closed: hitscan-kind + nosees.
Gate cliff (256,320]; far320 7409/1 cell, MAP10 gain lost whole.
Stuck repairs only by surrendering gain.

## Round 3 — D5-34 census + displacement + gate + disjoint
Census: MAP10 stuck +60 = 58 gained-window demo-intrinsic
(PLAYER_ONLY pays 72 in that window) + 2 divergence; E3M9 +6 = 0
gained-window, all pre-death path divergence. Knockback/friction/
thrust/slide displacement all falsified (best kbmelee 8073/15reg;
thrustround 10274 inflated, MAP10 death regress). Gate plateau
224–272 exact candidate, cliff (272,288]. Disjoint crosses:
cap40+lkstephitscan 10708/8reg, cap40+lkstepproj 10112/6reg
(MAP10 4518 highest seen), lkstepproj 9985/6reg — death totals up,
E1M6/E3M9 cells never repaired.

## Totals
~189 FULL forms + rung/census/eyes runs across 3 rounds, parallel-4,
FULL-first. Every lever class screened on candidate is closed:
chase geometry, step-up/slide/thing-blocking, lastknown/threshold
scope, nostep, spawnz, pickup, dedup, knockback, friction, thrust,
denominator gate/rounding/caps, jh scope. Remaining blocker is
exactly 2 stuck cells with two different proven causes.

## Keep-candidate recommendation (Glenn decision)
Keep **d3far256+jhnonproj** as the standing candidate, unintegrated,
pending Glenn's call among:
A. Integrate candidate accepting the 2 stuck cells as proven
   survival/divergence artifacts (+2868 FULL, zero death regression,
   PLAYER/WAKE identical) — engine change, then suite+E1M1+demo table.
B. Change stuck-metric semantics (e.g. window-normalized or
   PLAYER_ONLY-relative stuck) and re-grade all brackets — metric
   decision, no engine change until re-grade.
C. Screen a new lever class outside the closed set (e.g. hitscan
   damage rounding, pain-threshold scope, projectile impact-z).
No integration was performed under the strict rule as written.

## Drive / git
Round folders unzipped, private (shared=false, spot-hash verified):
sovereign-nodes-engine/ultradoom-workspace/2026-12-17-round{1,2,3}/
(see each round drive-uploads.json for links). PR11 docs:
D5-ROUND32, D5-ROUND33, D5-ROUND34, D5-3ROUND-CONSOLIDATED + QA jsons.
PR11 remains draft, unmerged. WAD payloads not duplicated;
wad-vault-local kept local.
