# D5 Round 33 — Round 2 of Glenn 3-round mandate — 17 Dec 2026

Baseline PR11 ed3269a (docs only; engine cc7c979), corpus 0/8, ladder
FULL 6977, PLAYER 199/932/77, WAKE 40/165/1475/96.
Parallel-4 isolated clones `~/workspace/d5-r33-round2/cloneA-D` (copies of
d5-r32-crosses clones), unified `-Dlane.exp` selector (Simulator md5
941f59d9… all clones), 768m SerialGC compile, 256m runs, 384m eyes.
Clean-room Route B, own Simulator only, no Doom source read.
**Zero strict survivors with any death gain. Nothing integrated.**
Strict rule: PLAYER/WAKE non-regress + FULL per-demo no death regression
+ no submetric (kills/sectors/items down, stuck up) regression cells.
63 FULL forms + 6 rung runs + 3 eyes this round. Full per-form table:
reports/full-table.md (also logs/ exp-*.txt, results.json).

## 1. Candidate verification (d3far256+jhnonproj)
- FULL replicated exact: 9845, k57/s144/st257/i81, deaths
  739/253/2091/604/922/4253/473/510, reg exactly 2 cells
  (E3M9 st125→131; MAP10 st33→93). md5 c0b6057e.
- PLAYER_ONLY byte-identical to baseline (md5 33ece826 both,
  s199/st932/i77). WAKE byte-identical (md5 c4f7db50 both,
  k40/s165/st1475/i96, contact 138/100/66/111/369/259/457/365).
- Base FULL anchor md5 5d67de2c replicated.

Stuck semantics (Demo.kt): player input (forward/side) with <0.1u
displacement, counted only before first death. Longer survival
mechanically accumulates demo-intrinsic stuck (PLAYER_ONLY MAP10
st180, E3M9 st150 vs FULL baseline 33/125 death-truncated). This is
why every MAP10/E3M9 death-gain form pays stuck; repair must either
displace the player path or shrink the gain window.

## 2. Chase step geometry / movedir (candidate+lever, all falsified)
diag707 6196, stepminus1 3605, stepplus1 4096, wantcard 5983,
want32 4665, want3 4195, desiredpri 3491, nopersist 3154, hold4 3002,
hold8 5898, hold32 6917, sweeprev 4001, sweepdesired 4481,
sweepnear 4021, sweepopplast 4481, blockedstay 3197 (3 demos no
death, st839, kills collapse), halfstep 3619, slideaxis 5567,
sc8 4967, sc32 5448. Every form: multiple death regressions.
Any chase-geometry/RNG-cadence change cascades and destroys the
candidate windows. Closed on candidate.

## 3. Step-up / slide / thing-blocking (candidate+lever)
- thingz 9946 (deaths 739/253/2091/604/922/4218/609/510) but 8 reg
  cells (E1M6 k, E2M4 s, E3M9 k/s/st, MAP10 st93, MAP22 k/st).
- thingradm1 8074, deaths …/2482/…, reg 2 cells (E3M9 st131,
  MAP10 st33→69): stuck improved, death gain halved. Bracket.
- thingradp1 4538, passnonmon 5153, passmonster 5961,
  stepup32 4252, stepup16 7463 (MAP10 death regress 958):
  all falsified with death regressions.

## 4. lastknown / threshold / lk-meleekind scoped (candidate+lever)
- lkstep 9949 / lkstepnonproj 9956: deaths up (E3M9 2730, MAP03
  1051) but 7–8 reg cells (kills/sectors/items, stuck worse).
- lkstepmelee 9127, deaths 739/253/2091/604/922/3535/473/510,
  reg 2 cells (E3M9 st131; MAP10 st33→86). Bracket: stuck −7,
  MAP10 death −718 vs candidate.
- lkcounter0 4795 falsified. thrpertic 8452 (E4M6 death regress),
  thrperticnonproj 8756 reg 2 cells (st131/st85, MAP10 3164),
  thrperticmelee = candidate exact (inert).
- Combos: lkstepmelee+thingradm1 7309 (MAP10 death regress 1717,
  st36 — stuck nearly repaired only by losing the gain);
  thingradm1+thrperticnonproj = thingradm1 exact.
- Without jh: d3far256+lkstepmelee 8695 reg 1 cell (MAP10 st86);
  d3far256+thingradm1 7642 reg 1 cell (MAP10 st69).

## 5. Projectile denominator gate tuning (+jhnonproj)
far192 = far192slope24 = slope48 = 9845 candidate deaths/stuck
(k55/i84 variants); far256slope32 9845 (s146); far256orslope32 =
slope24 = 9590 reg 3 (MAP10 k7→6 st89); far256ceil 7334 falsified
(E4M6/MAP10 death regress); far320 = far384 = 7409 reg 1 cell
(E3M9 st131 only, MAP10 gain lost whole 4253→1817). Gate cliff
between 256 and 320: the MAP10-critical shot(s) sit in (256,320].
No gate value trades gain for stuck repair.

## 6. jh scope variants (d3far256+scope)
Exact candidate (9845, md5 c0b6057e): jhnoseesnonproj,
jhnonprojranged, jhhitscan. Exact d3far256-alone (9413, 1 cell):
jhnonprojsees, jhnoseesmelee, jhmelee, jhnonprojmelee, jhcharge,
jhexplode, jhpain, jharch. jhnosees 9845 + MAP22 items reg.
Decomposition closed: E3M9 gain = hitscan-kind justHit clear when
target not seen, single-kind, no narrower scope exists.
far320+jhnonprojmelee 6977 reg [] but deaths identical to baseline
(no gain; k56/s112/st191/i73) — not a survivor, nothing to integrate.

## Eyes (verified read)
- candidate MAP10 DEMO2 --eyes-every 500: 26 captures/12 stuck,
  deathTic4253 st93 = FULL row; wall/liquid stuck frames, death
  frame, respawn continuation; no visual anomaly.
- candidate+lkstepmelee MAP10: 23/9, deathTic3535 st86 = FULL row.
- far320+jhnonproj E3M9 DEMO3 --eyes-every 700: 20/8,
  deathTic2091 st131 = FULL row; normal progression/death frame.
Capture non-mutating (rows match FULL logs).

## Verdict / keep candidate
No strict survivor; no integration. Keep candidate unchanged:
**d3far256+jhnonproj** FULL 9845 (+2868), zero death regression,
PLAYER/WAKE now byte-verified identical, 2 stuck cells.
Runner-up brackets: d3far256 alone 9413 (1 cell), far320+jhnonproj
7409 (1 cell, E3M9 only), candidate+lkstepmelee 9127 (2 cells,
st86), candidate+thingradm1 8074 (2 cells, st69).
Round-3 lever: stuck is demo-intrinsic in the gained window —
either a player-path displacement form (knockback/blocking scope)
that skips stuck segments without touching chase RNG, or accept
stuck-metric semantics change (Glenn call), or a form whose death
gain lands before the stuck segments.

## RSI
- Learned: chase geometry is a hard wall on candidate (20/20
  falsified, FULL ≤6917); scope decomposition closed jh to
  hitscan+nosees; gate cliff 256–320; stuck repairs only by
  surrendering gain (lk+thingrad combo st36 at death 1717).
- Friction: runtime restart killed batch3 at 16/23 (resumed via
  skip-existing, no re-runs); ~1 FULL/min parallel-4.
- One bounded revision: round 3 screens player-displacement /
  knockback-scope forms + stuck-segment census (where in gained
  window stuck accrues) before any new chase lever. Metric:
  regression cells 2→0 without death regression; survivors 0,
  brackets 4, unsupported 0. Builder≠reviewer; coordinator grades
  from logs/.
