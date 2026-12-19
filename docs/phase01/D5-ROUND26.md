# D5 Round 26 — Per-Demo First-Divergence Trace (15 Dec 2026)

Glenn authorized 15 Dec 2026 18:12 CST "D5 round 26: per-demo
first-divergence trace". Single-builder. Diagnostic
instrumentation only; no behavior change, no documented bug
found that justified a fix this round. Clean-room black-box
only; no Doom/Boom/MBF/OPL source consulted. Freedoom 0.13.0
workspace-only, SHA-256 verified (`freedoom1 7323bcc1…`,
`freedoom2 a8772e08…`); no WAD/demo data committed.

Baseline reproduced identical to round 25 final before edits
(FULL deaths 739/253/1659/604/922/1817/473/510, eight-death
6977). After instrumentation, the full 32-rung ladder output
is byte-identical to baseline once the new `trace=` field is
stripped — diagnostic code changes no playsim behavior, hash,
or metric.

## Instrumentation kept

`DemoCorpus.Report.trace` (excluded from state hash/saves,
printed by `tools-wad demo`): use press-edge outcomes
(HIT special / LOCKED / MISS, player position, facing angle,
nearest special + distance in map units), walk/use specials
activated, first 16 shot/kill/item tics, stuck segments
>=35 tics, longest sector-discovery stall, first >=350-tic
stall start, last new-sector tic. Note: the corpus runs the
full demo past player death, so kill/item tics after the
death tic are post-mortem sim continuation, and FULL facing
angles after death are not the demo's intended facing —
PLAYER_ONLY angles are the reference.

## Per-demo earliest divergence signals

- **E1M6** (death 739): no use press until 6667, MISS in every
  rung (PLAYER_ONLY nearest special 184u). PLAYER_ONLY sector
  stall begins 791, only 11 sectors. WEAPON kills at 54/164
  on schedule, then nothing until 1008 despite shots to 471.
  Path already off-route well before first use.
- **E2M4** (death 253): first use 1325 MISS everywhere
  (PLAYER_ONLY nearest 592u); stall from 127. WEAPON rung:
  157 shots, **0 kills** — shots connect with nothing, while
  WAKE/FULL kill 6/3 once monsters move into the line of
  fire. Earliest divergence is upstream of 1325 and already
  total for weapon aim.
- **E3M9** (death 1659): the exception. PLAYER_ONLY use 429
  MISS (519u) but 1162 HIT sp1 and 4066 HIT sp1, 51 sectors —
  the player path is substantially right with monsters inert.
  FULL/WAKE miss every use: monster interference (blocking,
  damage, knockback; contact 66, first damage 137) knocks
  the path off, or awake-monster placement does.
- **E4M6** (death 604): use 460 MISS everywhere (268u),
  stall from 234, first item 844 PLAYER_ONLY. WEAPON 60
  shots, 1 kill (1495). Off-route before first use.
- **MAP03** (death 922): use 299 HIT sp31 in every rung at
  identical position; items identical across rungs through
  247. In sync at least to ~299; use 1083 MISS everywhere,
  PLAYER_ONLY stall from 582. Divergence window 299–1083.
- **MAP10** (death 1817): use 1197 MISS everywhere (232u),
  stall from 72, the only >=35-tic stuck segments in the
  corpus (PLAYER_ONLY 903+35, 2695+44). WEAPON 199 shots,
  1 kill (252). Off-route early.
- **MAP22** (death 473): use 40 HIT sp23 identical position/
  angle 0 in every rung; items 273/277 identical; WEAPON
  kills 301/415 but FULL first kill 496 (target not where
  demo aims once monsters move); use 667 MISS everywhere.
  Divergence window ~415–667, monster-motion shaped.
- **MAP23** (death 510): walk special sp38 at 243 in every
  rung; stall from 265; PLAYER_ONLY items 0; WEAPON shots
  343–497 with no kill until 790 (FULL kills 445/474/483
  once monsters move); use 1210 MISS everywhere. Divergence
  by ~265–343.

## Common upstream causes, ranked (inference labeled)

1. **Player path drift before first use — primary.** In 6/8
   demos the first use press misses in PLAYER_ONLY (monsters
   inert, no RNG consumers in play), hundreds of units from
   the nearest special, and sector stalls begin at tics
   72–914. Whatever diverges is in movement/collision/
   thing-blocking/trigger geometry, upstream of every draw
   consumer rounds 19–25 tested. Only MAP03/MAP22 start
   provably in sync (identical use hits), and both diverge
   within a few hundred tics after.
2. **Weapon aim/target placement — secondary, possibly
   same root.** WEAPON-rung kill rates are near zero on
   E2M4 (0/157), MAP10 (1/199), E4M6 (1/60), MAP23 (2/81)
   while early shots kill on schedule where the path is
   cleanest (E1M6 54/164, MAP22 301/415). Consistent with
   angle/position drift putting targets off the aim line;
   a hitscan/autoaim model error is not excluded but would
   not explain PLAYER_ONLY use misses.
3. **Monster interference/motion — tertiary.** E3M9 proves
   it exists (PLAYER_ONLY hits, FULL misses) and MAP22's
   delayed first FULL kill suggests monster position error,
   but it cannot explain divergence in inert rungs.
4. **Not stuck, not sector count alone.** Almost no >=35-tic
   stuck segments; the player keeps moving, just along a
   wrong route (stalls = no new sectors while moving).

Next impact order: movement/collision exactness against the
two provably-in-sync starts (MAP03 window 299–1083, MAP22
window 415–667) — e.g. per-tic position trace vs use/item
anchors, thing-blocking radius/overlap form, slide/approach
form at the specific geometry in those windows; then weapon
aim form on E2M4. Draw consumers stay parked: trace shows
divergence precedes them in inert rungs.

## Verification

- Suite **191/191** (core 144, vanilla 34, ext 8, tools 5),
  manual kotlinc + JUnit Platform Console, TMPDIR in
  workspace. Gradle test remains laptop/CI leg.
- Ladder byte-identical to baseline modulo `trace=` field,
  all 32 rungs; FULL eight-death **6977**, corpus **0/8**.
  E1M1 anchor unchanged by construction (diagnostic-only;
  every rung hash identical).
- Report this file; QA
  `docs/qa/runs/2026-12-15_d5round26.json`. No
  WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 26 finds no fix; it
relocates the hunt: first divergence is player path drift in
inert rungs, before use/switch events and before any tested
RNG consumer matters.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
