# D5 Round 36 — Round 2 of 3 (census-first, new lever classes) — 18 Dec 2026

Baseline PR #11 head `c2044a2` (docs; engine `401b33b`
d3far256+jhnonproj integrated), corpus 0/8 (never demo-sync), FULL
739/253/2091/604/922/4253/473/510 = 9845, PLAYER_ONLY 199/932/77,
WAKE 40/165/1475/96, accepted stuck E3M9 131 / MAP10 93, anchor
5eefbb22. Parallel-4 JVMs, FULL-first, `-Dlane.exp` selector
Simulator built from in-tree source + census instrumentation +
new-class forms only; clean-room Route B, no Doom source consulted.
Census instrumentation is non-mutating: base FULL md5 `c0b6057e`
byte-identical to round 35, PLAYER_ONLY `33ece826`, WAKE `c4f7db50`.

**Zero strict survivors. Zero census-justified keep-candidates.
Nothing integrated.** 34 new-class forms + 4 crosses screened FULL;
8 death-non-regressing forms run PLAYER_ONLY+WAKE (all byte-identical
to base on both rungs); none gains a death tic, so none survives.

## Census (frozen at first death; full ledgers in census/)

Armor 0 in every window; stuck trivial (1–4 single tics); use-miss
absent (0–1 use edges, all HIT/none). Hitscan owns the early windows.

- **E2M4 death253** (firstDamage100): Shotgun Guy trio id63/103/13,
  13 pellet hits, 102/102 dealt hitscan; 12 execs, 34 pellets.
  Lateral==16 boundary pellet is first damage. Wake t11 sound-flood
  incl 2 cacodemons at dist1392/1613. Player 8 shots, 0 kills,
  shotgun pickup t142. RNG 556 draws: initLook150, lightBlink126,
  hitscanLateral68, spread48, moveCount48, missileGate18.
- **MAP22 death473** (firstDamage313): Shotgun Guy hitscan 90
  (id225 hp5, pain x3; id226 killing 12), Zombieman hitscan 12 at
  dist428, Imp projectile 9 spawned at dist1086. First shot t266
  sound-floods 42 monsters (Cyberdemon dist2060, revenants ~1771).
  Exec LOS false 4/12, none dealt. Player 0 kills pre-death.
  RNG 3504: moveDirStart1163, moveCount850, lightBlink826.
- **E4M6 death604** (firstDamage144): Zombieman hitscan 54, Imp
  projectile 63 (killing 21, id135 hp6). hp4 at t426, health to 14,
  no damage 426–604 while projectiles wall/infight (id135 kills
  id139). 41 execs, LOS false 2, queues to dist795.
  RNG 2867: lightBlink1650, lightFlicker150, initLook316.
- **E1M6 death739**: Zombieman hitscan 63, Shotgun hitscan 30
  (hits at dist707/481), Imp melee 15. Wakes 50, exec LOS false 3/35.
  RNG 7242: moveCount2129, moveDirStart1966, lightBlink1656.
- **MAP23 death510**: Imp projectile 42, Imp melee 18, Hell Knight
  melee 48 killing at dist60. 6 wakes, 4 damage events, RNG 494.

Census mechanism summary: early deaths are hitscan pellet volume at
close/mid range against an armorless player who has not yet killed
the shooters; far sound-flooded monsters mostly burn RNG draws
(chase direction/hold + sector lights dominate the stream in
MAP22/E1M6/E4M6) rather than dealing damage.

## Forms screened (34 + 4 crosses; full table in reports/)

New classes from census, none from closed classes (chase geometry,
step/slide, lastknown/threshold, nostep, spawnz, pickup, dedup,
displacement, denominator gate, jh scope, halfmz/lk-meleekind/
thrpertic): exec-LOS recheck, hitscan boundary/draw-placement/
vertical gate, pain scope, missile-gate range cap, attack cadence,
projectile impact geometry + damage-draw placement, melee exec
reach, wake reaction/sound range, sector-light RNG cadence,
player refire/raise.

- **Closest: execlos-all 9809** (deaths 798/253/2091/626/922/4127/
  482/510) — gains E1M6 +59, E4M6 +22, MAP22 +9, but MAP10 death
  4253→4127 with sectors 29→18, stuck 93→177, items 9→4 (11 reg
  cells). Exec-LOS is real but MAP10's window depends on unchecked
  execs. execlos-hs 9297 (MAP22 +35, MAP10 −580), execlosdraw-hs
  7762 (MAP10 2170). Crosses execlos-all+hsstrict 9657,
  execlos-all+gatecap896 6317, execlos-hs+hsstrict 9352: no rescue.
- **hsstrict 9823** (lateral < radius): MAP22 +18 but E2M4
  253→213 (boundary pellet removal shifts stream), 6 reg cells.
  hsstrict+react9 9706.
- **Death-identical, no gain** (PLAYER/WAKE byte-identical):
  hsvert, projzrad, projzstrict, projxyle, raise6, raise8 fully
  inert on FULL too; painle 9845 (MAP03 k/i down), cont4 9845
  (MAP22 k/i down).
- **Near-base single death cell**: react9 9728 (MAP03 922→805),
  react7 9784 (E2M4 253→192). Reaction value is load-bearing at 8.
- **Falsified hard**: hsdmgdraw 4128, painkeeppend 4795,
  painnojusthit 7302, painplayeronly 6765, painplus1 4067,
  painminus1 4459, gatecap896 6273 / gatecap640 4563 (MAP22/E4M6
  gains, E1M6/E3M9/MAP10 collapse), hswindup9 4949 / 11 4270,
  projwindup9 4968 / 11 4470, hsrecover4 7557, projrecover4 5311,
  projdmgspawn 5360 (E4M6 +432, MAP10 −3117), meleerad 6647,
  sounddist1024 4481, light8 4189, refireplus1 4477 (MAP22 896,
  MAP10 401), refireminus1 4031. Cadence/draw-placement/stream
  perturbations collapse MAP10/E3M9 windows first — same signature
  as every prior round: the integrated windows are stream-fragile.

## Eyes (verified read)

Base death frames: E2M4 t253 (223 captures, facing wall, shotgun
guys at frame edges), MAP22 t473 (72, open cavern, monsters
visible), E4M6 t604 (74, corridor, imp projectile visible).
Best form execlos-all: E2M4 253, MAP22 482 (65), E4M6 626 (70),
MAP10 4127 (26, stuck177). Capture non-mutating, death tics match
FULL rows. No visual anomaly.

## Verdict / Round 37 direction

Every census-suggested new class is now inert, single-cell
regressing, or falsified; the only death-positive mechanism found
is exec-LOS (execlos-all +90 across E1M6/E4M6/MAP22) paid for in
MAP10. Recommended Round 37 (final): (1) scope execlos by kind/
range/target (melee-only, missile-only, hitscan-only already done;
dist-gated exec-LOS, player-target-only) to find whether MAP10's
loss is one kind; (2) if that fails, close the mandate with
9845 standing and census MAP10/E3M9 windows as the remaining
stream-fragile pair. Do not re-screen cadence/pain/draw-placement:
36 forms say the stream, not the mechanism, owns those cells.

## RSI

- Learned: census-first paid — hitscan volume + armorless player +
  far-monster RNG burn is the early-death mechanism; exec-LOS is
  the first new mechanism with multi-map gains, and its MAP10 cost
  localizes the final round.
- Friction: FULL slot ~3–4 min under cell CPU cap; 38 forms +
  18 rungs + 7 eyes ≈ 55 min wall. Census string templates build
  even when frozen (post-death demos) — lazy census would cut slot
  time; not worth a recompile mid-round.
- One bounded revision: future census rounds gate census templates
  behind a lazy lambda. Metric: survivors 0, keep-candidates 0,
  inert 6, death-identical 8, closest execlos-all 9809/11reg,
  unsupported 0. Builder≠reviewer.
