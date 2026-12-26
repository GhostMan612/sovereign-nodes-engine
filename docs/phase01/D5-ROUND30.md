# D5 Round 30 — Monster Chase Step Geometry / Direction Choice (16 Dec 2026)

Glenn authorized 16 Dec 2026 "Continue D5 round 30: chase
step geometry" on the plan prepared 15 Dec late
(`~/workspace/proactivity/doom-d5-round30-2026-12-15/`).
Single-builder. Clean-room documentation/black-box only; no
Doom/Boom/MBF/OPL source consulted. Freedoom 0.13.0
workspace-only; no WAD/demo data committed. No Drive refresh.
Starting head `793163d` (demo APK D1–D5), draft PR #11.

Question: the chase direction-choice forms were last judged
rounds 7–9 at baselines 2855–3603, before the round-15
footprint-floor fix nearly doubled survival to 6977. A form
falsified against a broken floor is not falsified against
this engine. Round 30 retests them one variable at a time on
the 6977 baseline, judged WAKE first, FULL as falsification;
keep only non-mixed documented forms. PLAYER_ONLY and WEAPON
were identical to baseline in every experiment (monsters
inert on those rungs), as expected.

Baseline reproduced identical before edits: FULL deaths
739/253/1659/604/922/1817/473/510, eight-death 6977, kills
52; PLAYER_ONLY sectors 198, stuck 1004, items 70; WEAPON
kills 18; WAKE kills 40, sectors 163, stuck 1490, items 95,
contact 138/100/66/111/369/259/457/365. E1M1 anchor
`5eefbb22…` unchanged.

## Chase trace (diagnostic, kept)

`Simulator.chaseStats` + `chase=` trace field, excluded from
hash/snapshot/saves, no RNG: per cadence chase step outcome
(persisting hold / fresh desired / random detour / no move),
blocked-persisting count, random-sweep entries, single-pick
counterfactual (first random candidate moved / blocked but a
later sweep candidate saved the step / no candidate moved),
candidate trials, hold sums. Ladder byte-identical to
baseline modulo the new `chase=` field, all 32 rungs.

Blast radius of the 8-trial sweep (WAKE rung, 8 demos):
377,141 chase steps — persist 217,805, desired 18,254,
detour 75,775, no-move 65,307; blocked-persisting 123,210;
sweep entered 141,082 times; first random candidate moved
30,638, was blocked but a later candidate saved the step
45,137, no candidate moved 65,307; 1,025,551 candidate
trials. The sweep saves a move on roughly one step in eight
corpus-wide — finding 1 is not a corner case. FULL rung
same shape (325,250 steps, pick 28,637/43,022/45,986).

## Experiments (all reverted)

1. **Single random pick** (documented singular "randomly
   picks another direction"; blocked pick = no move, hold
   semantics unchanged): WAKE kills 40→48 but sectors
   163→152, items 95→89, stuck 1490→1491, contact later
   MAP10 259→555 and MAP23 365→451; FULL 6977→4446.
   Mixed WAKE + FULL collapse. The documented prose form as
   modeled is falsified on this baseline — either the pick
   is not singular, or a compensating consumer/form outside
   this set pairs with it. Do not retest alone.
2. **Nearest-direction quantization** (22.5° half-sector,
   replacing 2:1 threshold): WAKE kills 49, sectors 161,
   items 86, stuck 2524, contact later MAP23 365→482;
   FULL 3825. Worse than its round-9 verdict relative to
   baseline. 2:1 threshold stands.
3. **Diagonal 1/√2 component scaling**: WAKE kills 48,
   sectors 169, items 88, stuck 1674, contact later E1M6
   138→249; FULL 4561. Full-component diagonal stands.
4. **Reverse-direction-last** inside the persistence model:
   WAKE kills 43, sectors 165, items 98, stuck 1665,
   contact later MAP10 259→555, MAP23 365→450; FULL 4221.
   Candidate reordering still falsified (round 7 verdict
   holds on the current engine).
5. **Hold draw only for detours** (fresh desired re-choice
   holds 0, re-derives every step): WAKE kills 45, sectors
   155, items 68, stuck 1899, contact later E1M6 138→247;
   FULL 3604. Independent hold draw on every fresh choice
   stands.
6. **Blocked persisting direction consumes the step** (no
   same-step random sweep): WAKE kills 40→21, sectors 182,
   items 83, stuck 2269; FULL three demos end without
   death (E1M6/E3M9/MAP10 survive to final tic) but kills
   collapse — chase trace shows why: 113,377 of 114,431
   FULL steps no-move, blocked-persisting never decrements
   the hold, so monsters paralyze permanently against the
   first obstacle. Survival here is a paralysis artifact,
   not sync; falsified. (Aggregate FULL death total 3197
   counts survivals as 0 and is not comparable.)

No chase-geometry form survived; every variant was mixed
WAKE with FULL collapse, the same signature as rounds
19–29. Inference labeled: the standing model (persisting
hold, 8-trial sweep from a random start, 2:1 desired
threshold, full-component diagonals, independent hold draw)
is either the documented-shape truth and the remaining
desync is upstream (player path, round 26) or in a consumer
outside every set tested so far, or the true form pairs two
of these changes together — bundling is not licensed by any
non-mixed single-variable signal in this round. Chase
geometry joins symmetric overlap on the do-not-retest-alone
list.

## Verification

- Suite **199/199** (core 152 incl. 1 new D5r30 chase-stats
  test, vanilla 34, ext 8, tools 5), manual kotlinc + JUnit
  Platform Console, TMPDIR in workspace. Gradle test remains
  laptop/CI leg. No behavior change kept: final ladder
  identical to baseline all four rungs modulo `chase=`
  trace field; FULL eight-death 6977, corpus 0/8. E1M1
  anchor unchanged `5eefbb22…`.
- Report this file; QA
  `docs/qa/runs/2026-12-16_d5round30.json`; constant audit
  and clean-room source log updated. No WAD/demo/commercial
  data committed. Runtime restart interrupted the first
  variant ladder mid-run; partial output discarded, ladder
  rerun clean (singlepick verdict from the clean rerun).

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 30 exhausts the
chase-geometry candidate set on the current baseline
without a non-mixed form. Next impact candidates: paired
forms only with a documented basis, player-path exactness
(round 26 upstream signal), or pause D5 for the license
decision / demo laptop leg — Glenn's call.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no
merge, no CI, main untouched).
