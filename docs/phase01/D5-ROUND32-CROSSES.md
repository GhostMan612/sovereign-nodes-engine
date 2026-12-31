# D5 Round 32 Crosses — Round 1 of Glenn 3-round mandate — 17 Dec 2026

Baseline PR11 cc7c979, corpus 0/8, ladder FULL 6977, PLAYER 199/932/77,
WAKE 40/165/1475/96 contact 138/100/66/111/369/259/457/365.
Parallel-4 isolated clones `~/workspace/d5-r32-crosses/cloneA-D` (copies of
d5-parallel6/lane7-proj-speed at cc7c979), unified `-Dlane.exp` selector
(Simulator md5 aab6606b… all clones), 768m SerialGC compile, 256m runs,
384m eyes. Clean-room Route B, own Simulator only, no Doom source read.
Anchors replicated exact md5: base 5d67de2c, halfmz 1afc232f,
jhcleargate b5468f2c, halfmz+jhcleargate 53a46945.
**Zero strict survivors. Nothing integrated/kept in engine code.**
Strict rule: PLAYER/WAKE non-regress + FULL per-demo no death regression
+ no submetric (kills/sectors/items down, stuck up) regression cells.

Exact bracket definitions (from d5-crosses + d5-parallel5/6 lane reports):
- dist3dm: monster-only (ownerId>=0) projectile spawn denominator =
  3D distance isqrt(dx²+dy²+dz²) (units) instead of horizontal dist, xy+z.
- distceilslow: speed<=10 only, denominator = ceil(horizontal dist).
- halfmz: monster-only, proj.zRaw += proj.momZRaw/2 at spawn.
- jhcleargate: chase, if decisionStep (canDecide && stepCounter==0)
  thing.justHit=false before goal/step (queued attacks return earlier).
- lk-meleekind / threshold-pertic / nostep: prior brackets, not re-run
  (definitions in d5-parallel6 consolidated; crosses already falsified).

## Main crosses FULL (deaths E1M6/E2M4/E3M9/E4M6/MAP03/MAP10/MAP22/MAP23)
PLAYER_ONLY and WAKE byte-identical to baseline for all four crosses
(md5 33ece826 / c4f7db50; PLAYER s199/st932/i77, WAKE k40/s165/st1475/i96).

| # | form | FULL | k/s/st/i | deaths | regression cells |
|---|---|---|---|---|---|
| base | base | 6977 | 53/111/191/73 | 739/253/1659/604/922/1817/473/510 | — |
| 1 | dist3dm+jhcleargate | **9590** | 55/140/253/81 | 739/253/**2091**/604/922/**3998**/473/510 | E1M6 k12→11 s11→8 i17→12; E3M9 st125→131; MAP10 st33→89; MAP22 i7→6 |
| 2 | dist3dm+halfmz+jhcleargate (triple) | 8362 | 52/137/238/78 | 739/253/2091/604/922/2770/473/510 | E1M6 k/s/i; E3M9 st; MAP10 k7→4 st33→74; MAP22 i |
| 3 | dist3dm+halfmz | 7930 | 52/119/232/76 | 739/253/1659/604/922/2770/473/510 | E1M6 k/s/i; MAP10 k/st |
| 4 | distceilslow+jhcleargate | 8981 | 54/141/250/85 | 739/253/2091/597/922/3396/473/510 | E1M6 s/i; E3M9 st; E4M6 d604→597 st3→4; MAP10 st |
| ref | dist3dm | 9158 | 54/122/247/78 | …/3998/… | E1M6 k/s/i; MAP10 k7→6 st |
| ref | distceilslow | 8549 | 56/139/244/83 | …597…3396… | E1M6 s/i; E4M6 d/st; MAP10 st |
| ref | halfmz+jhcleargate | 8362 | 52/142/238/76 | …2091…2770… | E2M4 i; E3M9 st; MAP10 k/st; MAP22 i |

Verdicts (brackets, not survivors):
1. dist3dm×jhcleargate exactly additive death (9158+432=9590), zero death
   regression, MAP10 kills repaired 6→7 by interaction. Strong bracket.
2. Triple = halfmz+jh deaths exactly; dist3dm MAP10 gain annihilated by
   halfmz (same MAP10 window). Falsified as stack.
3. dist3dm×halfmz replicates lane7 7930, gains don't stack. Falsified.
4. distceilslow×jh exactly additive (8549+432), MAP22 items repaired,
   but E4M6 death −7 inherited. Bracket, weaker than (1).

## (5) dist3dm distance/slope variants (monster-only denominator forms)
| form | FULL | deaths MAP10 | regression cells |
|---|---|---|---|
| **d3far256** (3D denom only if horiz dist>256) | **9413** | **4253** | **MAP10 st33→93 only** |
| d3slope32 (only if \|dz\|>32) | 9158 | 3998 | MAP10 k7→6, st33→89 (E1M6 repaired) |
| d3threeq (dist+¾(dist3−dist)) | 8956 | 3796 | MAP10 k7→5, st |
| d3ceilslow (ceil 3D, spd≤10) | 8989 | 3836 | E1M6 s/i, E4M6 d/st, MAP10 k/st |
| d3half / d3quarter | 8556/8556 | 3396 | E2M4 i9→8, MAP10 k/st |
| d3cap32 | 8556 | 3396 | E1M6 k/s/i, E2M4 i, MAP10 st |
| d3xy (=dist3dm metrics) | 9158 | 3998 | same as dist3dm — xy denom carries all |
| d3zonly | 6977 | 1817 | E2M4 s/i — z denom alone falsified |
| d3far512 / d3slope64 | 6977 | 1817 | none, metric gains only — gate too tight, gain lost |
| d3near256 | 6744 | 1584 | MAP10 death regress — near-only falsified |
| d3cap16 | 6562 | 1402 | E1M6 k/s/i, MAP10 death — falsified |

Ingredient refinement: E1M6 regression comes from near/flat shots;
far-only (>256) or slope-gated (>32) 3D denominator repairs E1M6 whole
and d3far256 exceeds dist3dm (+255, MAP10 4253). Remaining blocker is
MAP10 stuck alone.

Follow-on crosses of refined forms:
| form | FULL | regression cells |
|---|---|---|
| **d3far256+jhnonproj** | **9845** | **E3M9 st125→131; MAP10 st33→93 (2 cells)** |
| d3far256+jhcleargate | 9845 | + MAP22 i7→6 (3 cells) |
| d3slope32+jhnonproj | 9590 | E3M9 st; MAP10 k/st |
| d3far256+halfmz+jhnonproj | 8362 | E3M9 st; MAP10 k/st (halfmz annihilates again) |

## (6) halfmz×jhcleargate regression-cell decomposition
- jhnonproj (clear justHit only for non-PROJECTILE attackKind):
  single FULL 7409, reg E3M9 st only (MAP22 items repaired);
  halfmz+jhnonproj 8362, reg 3 cells (E3M9 st, MAP10 k/st) —
  E2M4 items + MAP22 items both repaired vs halfmz+jhcleargate.
- jhproj: single 6977 (MAP22 i reg only, no E3M9 gain);
  halfmz+jhproj 7930 — projectile-kind clear carries the item
  regressions, non-projectile carries the E3M9 gain. Clean split.
- jhsees: identical to base (5d67de2c); halfmz+jhsees = halfmz.
  jhnosees: halfmz+jhnosees = halfmz+jhcleargate exact (53a46945).
  Gain is entirely from clearing justHit when target NOT seen.
- quartmz+jh 8362 (E2M4 i repaired, MAP10 k/st remain);
  threequartmz+jh = halfmz+jh metrics. Z-fraction doesn't repair MAP10.

## Eyes (verified read)
- d3far256+jhnonproj MAP10 DEMO2 --eyes-every 500: 26 captures/12 stuck,
  deathTic4253 k7 s29 st93 i9 = FULL row; contact sheet read: normal
  progression, wall/liquid stuck frames, death frame 4253, respawn
  continuation; no visual anomaly.
- d3far256+jhnonproj E3M9 DEMO3 --eyes-every 700: 20 captures/8 stuck,
  deathTic2091 k8 s31 st131 i17 = FULL row; death frame 2091, normal.
- dist3dm+jhcleargate MAP10: 23 captures/9 stuck, deathTic3998 k7 st89.
Capture non-mutating (rows match FULL logs).

## Verdict / keep candidate
No strict survivor (best forms blocked by stuck cells only).
Keep candidate for next round (NOT integrated): **d3far256+jhnonproj**
FULL 9845 (+2868 over ladder), zero death regression, PLAYER/WAKE
expected identical by construction (monster-attack forms; main crosses
verified identical — candidate rungs to verify next round), 2 stuck
regression cells. Runner-up d3far256 alone 9413, 1 cell.
Next-round lever: repair MAP10/E3M9 stuck (chase/step forms that don't
touch MAP10 survival window) or stuck-metric semantics audit.

## RSI
- Learned: regression-repair screening works — scope decomposition
  (far/slope gate, nonproj, nosees) removed 4 of 6 regression cells
  from cross (1) while raising FULL 9590→9845. Pre-state: stuck is now
  the sole blocker class; every MAP10-gain form pays stuck +41..+60.
- Friction: 4-clone compile ~3.3min, FULL form ~3.5min wall under
  contention; 45 FULL/rung runs + 3 eyes this round.
- One bounded revision: next round screens stuck-repair levers against
  d3far256+jhnonproj directly (not base), FULL-first, and verifies
  candidate PLAYER/WAKE before any keep call. Metric: regression cells
  2→0 without death regression; survivors 0, brackets 4, unsupported 0.
  Builder≠reviewer; coordinator grades from logs/.
