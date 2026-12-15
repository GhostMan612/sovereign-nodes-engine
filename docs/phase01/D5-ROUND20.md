# D5 Round 20 — Blood Draw-Count Sweep (15 Dec 2026)

Glenn authorized 15 Dec 2026 07:03 CST "Continue D5 round 20:
blood sweep", then fresh go-ahead 07:05 CST after an
execution-risk flag stopped the first attempt before any edit:
"Go ahead despite the execution-risk flag: run git/build
commands in the sovereign-nodes-engine clone and build D5
round 20" (single-builder), executing the prepared plan
`d5-round20-plan-2026-12-15.md`. Clean-room
documentation/black-box only; no Doom/Boom/MBF/OPL source
consulted. Freedoom 0.13.0 workspace-only, SHA-256 verified
(`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no WAD/demo
data committed.

Baseline reproduced identical to round 19 final on all 32
rungs before edits: FULL deaths 739/253/1659/604/922/1817/
473/510, eight-death total 6977; WAKE kills 40 / sectors 163 /
stuck 1490 / items 95, contact 138/100/66/111/369/259/457/365;
PLAYER_ONLY sectors 198, stuck 1004; E1M1 `5eefbb22…` tic
1244 HP 100. One variable per ladder run, falsification rule
throughout (mixed WAKE reverts even if FULL rises), judged on
WAKE metrics, not death tic.

## Why

Round 19 ran the documented active draw (3/256 per Chase)
isolated, blood excluded, and it falsified in every placement.
That pointed at a missing compensating draw consumer, with
blood the documented-but-unmodeled candidate
(`blood-active-draw-research-2026-12-15.md`): verified that
splats consume playsim RNG interleaved with damage/pain/
dispersal including melee, frames scale with damage, puff
instead of blood for NoBlood/inanimate things; draw count,
form, order, and puff parity undocumented. Every blood form
below is therefore **assumed**; a win would have been
demo-evidence inference, never documentation.

Assumed placement (all runs): N playsim draws at splat spawn,
after the damage and pain-chance rolls for that hit; killing
hits (no pain roll in this stack) draw before kill side
effects; inert PLAYER_ONLY/WEAPON rungs still draw (splat
spawns). All damage routes through `damageThing` — hitscan,
melee, projectile, radius, crusher, burn — so all draw alike;
player damage excluded, labeled. PLAYER_ONLY was identical
to baseline in every run (198 sectors / 1004 stuck).

## Experiments — all reverted

1. **Blood alone, N=1.** FULL eight-death **6977→4594**;
   WAKE kills 40→42 but sectors 163→154, stuck 1490→2362,
   items 95→67, contact mixed (E1M6 138→248, MAP10 259→179,
   MAP22 457→531). Mixed WAKE. **Reverted.**
2. **Blood alone, N=2.** FULL **6977→4840**; WAKE sectors
   163→166 but kills 40→39, stuck 1490→3189, items 95→77.
   Mixed WAKE. **Reverted.**
3. **Blood alone, N=3.** Best WAKE aggregate of the sweep —
   sectors 163→187, kills 40→53, contact earlier/equal on
   7/8 (MAP10 259→182, MAP22 457→425; E1M6 138→141) — but
   stuck 1490→1673, items 95→90, and FULL collapsed
   **6977→3875**. Mixed WAKE plus FULL collapse (round 19
   variant-d precedent). **Reverted**; N=3 carried forward as
   best-WAKE form for steps 4–5.
4. **Puff parity at N=3.** Same 3 draws on puff as blood:
   NoBlood/inanimate thing hits plus player/monster hitscan
   pellet misses (melee misses and player-hit pellets draw
   nothing, labeled). WAKE sectors 155 / kills 48 / stuck
   1864 / items 82 — worse than blood-only N=3 on every WAKE
   aggregate; FULL **6977→3849**. **Reverted.**
5. **Blood N=3 + late active (compensating-consumer test).**
   Round 19 late-placement active draw (3/256, byte<3
   assumed, active-sound things only, after movement/
   bookkeeping) paired with best-WAKE blood. WAKE sectors
   146 / kills 40 / stuck 2077 / items 74, contact later on
   E1M6 (138→248) and MAP22 (457→494); FULL **6977→4662**
   (better than blood N=3 alone, still collapse). Mixed
   WAKE. **Reverted.**
6. **Blood N=1 + late active** (the plan's one allowed second
   combination). FULL **6977→6531**, closest to baseline of
   any draw form yet, MAP10 death 1817→3156, FULL kills
   52→60 — but WAKE sectors 163→135, stuck 1490→3246, items
   95→78, contact MAP10 259→555. Mixed/bad WAKE; FULL is
   reported, never the selector. **Reverted.** No wider
   search, per plan.

Conclusion: the compensating-consumer hypothesis is **not
confirmed in the tested forms**. Blood alone, puff parity,
and blood+late-active at N=3/N=1 all falsify on WAKE. That
does not falsify the documented existence of either draw;
untested variants remain (placement before pain roll, player
blood, per-type NoBlood exceptions, chase-call cadence), but
the plan stops the draw search here so the signal stays
clean. Experiment record kept as a comment at the M6 stagger;
constant audit and clean-room source log updated.

## Verification

- Suite **190/190** (no draw form kept, no new tests),
  manual kotlinc + JUnit Platform Console, TMPDIR in
  workspace. Gradle test remains laptop/CI leg.
- **E1M1 hash unchanged** `5eefbb22…` tic 1244, HP 100,
  kills 5/17, levelComplete, replay match.
- Final ladder identical to baseline: FULL deaths
  739/253/1659/604/922/1817/473/510, eight-death **6977**;
  WAKE/PLAYER_ONLY identical. Report this file; QA
  `docs/qa/runs/2026-12-15_d5round20.json`; constant audit
  updated. No WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 20 closed the blood/active
draw bracket from the other side: neither draw alone, nor
puff parity, nor the pair in tested forms survives WAKE
judging; the corpus is exactly where round 19 left it.

Next impact order: bbox support form itself (which
lines/sectors count toward footprint floor; opening form may
overestimate ledge-edge support), judged PLAYER_ONLY/WAKE;
spawn-draw form only with new documentation; steering bend
rate needs a corpus that survives to a revenant shot.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
