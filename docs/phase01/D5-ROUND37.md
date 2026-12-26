# D5 Round 37 — Round 3 of 3 (execlos decomposition) — 18 Dec 2026

Baseline PR #11 head `e4075c2` docs (engine `401b33b`
d3far256+jhnonproj integrated), corpus 0/8 (never demo-sync), FULL
739/253/2091/604/922/4253/473/510 = 9845, PLAYER_ONLY 199/932/77,
WAKE 40/165/1475/96, accepted stuck E3M9 131 / MAP10 93, anchor
5eefbb22, suite 209/209 (unchanged; nothing integrated).
Parallel-4 JVMs, FULL-first, composable `-Dlane.exp` selector
Simulator from in-tree source; clean-room Route B, no Doom source
consulted. Base repro exact: FULL md5 `c0b6057e`, PLAYER_ONLY
`33ece826`, WAKE `c4f7db50`; `el` (execlos-all) byte-identical to
round 36's 9809 log. Census lazy/non-mutating, frozen at first
death. One VM restart mid-wave; resumed from checkpoints, zero
completed forms re-run.

**Zero strict survivors. One death-positive candidate
(el-gt256, 10091) that is NOT census-justified under the mandate
bar (regs are not only gained-window stuck) — nothing integrated.
Glenn call required (options below).** 41 scoped/cross forms FULL,
7 rung runs, 6 census, 6 eyes.

## Decomposition verdicts

- **Kind**: melee-only byte-identical to base (no LOS-false melee
  exec ever matters); monster-target-only byte-identical;
  player-target = all-scope deaths. Hitscan-only 9297 (MAP10 −580,
  MAP22 +35); missile-only/non-hitscan 9873 (E1M6 +85, E4M6 −61,
  MAP22 +4); missile+hitscan = all-scope 9809. MAP10's −126 under
  execlos-all is a hitscan+missile interaction, not one kind:
  neither kind alone at any tested scope reproduces the combined
  gains, and hitscan alone is MAP10-negative.
- **Range** (block exec only when dist > N): gt128/gt192/gt224 =
  9809 (MAP10 4127); **gt256 = 10091** (798/253/2091/626/922/
  4409/482/510; E1M6 +59, E4M6 +22, MAP10 +156, MAP22 +9, zero
  death regression, 6 reg cells); gt288/gt320/gt384 = 9313
  (MAP10 3631); gt512 9857 (E4M6 −66); gt768 9869 (E1M6 −13);
  gt1024 9875 (MAP22 +30 only). Inverse le256 deaths identical
  (kills −1 E2M4/E3M9), le512 9678 (MAP10 4127 exactly). The peak
  is a single threshold wide: 224 and 288 both lose MAP10.
- **Target**: el-gt256-player = 10091 same deaths/regs, better
  k/s/i (64/151/390/86); el-gt256-missilehs and el-gt256-volley
  byte-identical to el-gt256. Kind-split at gt256: missile-only
  9873 (E4M6 −61), hitscan-only 9297 — the gain needs both kinds.
- **Placement**: windup-cancel 8662 falsified (E1M6 1009/MAP22 559
  but MAP10 2783, E4M6 −69); volley-gating inert (byte-identical
  at both scopes — no LOS-false volley burst fires pre-death);
  decision placement already LOS-gated in-tree (`canDecide && sees`
  queues), so exec is the only unchecked placement.
- **LOS strictness**: center 7924, feet 5370, margin8 9039 all
  falsified; noreject/strictopen byte-identical to all-scope
  (REJECT never the deciding blocker; opening-boundary equality
  never occurs); rejectonly deaths/submetrics identical to base
  (hash differs — REJECT-only blocking changes no scored cell);
  top (target z+56) 10141 but E1M6 death −3 and 14 reg cells;
  gt256+top same deaths, 11 cells.
- **Crosses of gt256**: +hsstrict 9939 (E1M6 −53, E2M4 −40),
  +react9 9783 (MAP03 −308), +lkstepproj 10356 (MAP10 4762 but
  E1M6 death −29, 12 reg cells). All disjointness hopes fail:
  every cross trades a death cell for MAP10.

## Candidate census (why gt256 is not census-justified)

PLAYER_ONLY and WAKE byte-identical to base for gt256 and
gt256-player. But FULL regs: E1M6 items 17→14, E3M9 sectors
31→30 (no death gain there), MAP10 sectors 29→23 / stuck 93→207 /
items 9→6, MAP22 stuck 1→20. Not only gained-window stuck.

Exec census (frozen at death; full ledgers in census/): base
MAP10 has exactly **one** LOS-false exec pre-death — t782
Chaingunner hitscan dist488, the first-damage event (15 dealt).
Blocking far execs removes it (firstDamage 782→1042) and the
whole MAP10 path diverges: stuck segments multiply from t1242,
sectors/items fall, death +156. E1M6 blocks 2 execs (Imp missile
dist681 t514, Shotgun hitscan dist798 t742), E4M6 blocks 3,
MAP22 blocks 4; E3M9 base has zero LOS-false execs yet still
loses a sector under gt256 (pure stream divergence). Mechanism
volume is 1–4 execs per map and the threshold peak is one step
wide — this is stream-fragile divergence, the same signature as
every falsified bracket, not a robust mechanism. It may still be
worth keeping (exec-LOS recheck is principled; far through-wall
execs are wrong), but that is a Glenn keep-call like
d3far256+jhnonproj, not an auto-integrate under the stated bar.

## Eyes (verified read)

Base MAP10 26 captures/12 stuck death4253 stuck93; gt256 MAP10
29/15 death4409 stuck207; base E1M6 84/9 death739; gt256 E1M6
85/10 death798, E4M6 70/4 death626, MAP22 61/3 death482. All
match FULL rows; capture non-mutating; no visual anomaly beyond
the MAP10 stuck growth already in the numbers.

## Glenn call options

1. **Keep 9845** (Phoenix recommendation under the mandate bar):
   close the 3-round mandate; gt256 recorded as candidate.
2. **Integrate el-gt256-player** as a Glenn keep-candidate
   (10091, +246, zero death regression, PLAYER/WAKE identical,
   accept 6 reg cells incl. MAP10 stuck 207 as new accepted
   cell): suite + anchor + docs, same procedure as the
   d3far256+jhnonproj integration.
3. Integrate el-top/gt256+lkstepproj (10141/10356): not
   recommended — both buy MAP10 with an E1M6 death regression.

## RSI

- Learned: execlos decomposes cleanly by target (player-only =
  all) and kind (melee/monster inert), but range is a needle:
  one threshold (256) of nine tested is death-positive, and
  census shows 1 blocked exec owning MAP10's whole gain.
- Friction: FULL slot ~3–5 min under cell CPU cap; 41 forms +
  7 rungs + 6 census + 6 eyes ≈ 70 min wall incl. one restart.
  Lazy census worked (no string cost in batch runs).
- One bounded revision: candidate census (blocked-exec count +
  first-divergence tic) is now mandatory before any keep-call —
  it separated mechanism from stream artifact here in one run.
  Metric: survivors 0, candidates 1 (not justified), inert 4
  (melee, monster, volley, noreject/strictopen-identical),
  unsupported 0. Builder≠reviewer.
