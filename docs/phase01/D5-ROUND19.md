# D5 Round 19 — Active Draw Isolated (15 Dec 2026)

Glenn authorized 15 Dec 2026 05:54 CST: "Continue D5 round 19:
active draw isolated" (single-builder), executing the prepared
plan `d5-round19-plan-2026-12-15.md`. Clean-room
documentation/black-box only; no Doom/Boom/MBF/OPL source
consulted. Freedoom 0.13.0 workspace-only, SHA-256 verified
(`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no WAD/demo data
committed. Blood excluded entirely, per plan.

Baseline reproduced identical to round 18 final on all 32
rungs before the experiment verdicts were taken: FULL deaths
739/253/1659/604/922/1817/473/510, eight-death total 6977;
WAKE kills 40 / sectors 163 / stuck 1490 / items 95, contact
138/100/66/111/369/259/457/365; PLAYER_ONLY sectors 198,
stuck 1004; E1M1 `5eefbb22…` tic 1244 HP 100. One variable per
ladder run, falsification rule throughout, judged on WAKE
metrics, not death tic.

## Why

The parallel research agent
(`blood-active-draw-research-2026-12-15.md`) split blood/active
cleanly: active sound is documented exactly — 3/256 (1.17%)
per Chase call (Eternity Wiki DeHackEd/BEX Thing Block, Action
sound field; DoomWiki A_Chase corroborates) — while blood's
form is undocumented. Round 8 bundled the active draw with
guessed blood draws and reverted as a bundle (3603→3140); the
documented active draw alone had never run isolated. Per-
monster active-sound presence is documented in the DoomWiki
monster data tables: every vanilla chasing monster defines an
active sound; Commander Keen and Boss Brain do not chase and
define none.

## Experiments — all reverted

1. **Active alone, documented form, early placement.** One
   playsim draw per chase step, byte < 3 (assumed direction),
   only for things with a defined active sound (new
   `activeSound` registry data), placed before attack
   decisions so attack-transition chase calls still roll
   ("every time it calls the Chase codepointer", assumed).
   FULL eight-death **6977→4167** (E3M9 1659→523, MAP10
   1817→667, E1M6 739→469; MAP03/MAP22 improved); WAKE mixed:
   kills 40→41 but sectors 163→162, stuck 1490→1778, items
   95→78, contact later on E1M6/E4M6/MAP10, earlier MAP22.
   **Reverted.**
2. **Variant b — no-attack chase steps only.** Draw moved
   after the attack-decision block; attack-transition calls
   return before rolling. FULL **6977→4934**; WAKE identical
   to experiment 1 (WAKE decides no attacks by construction).
   **Reverted.**
3. **Variant d — late order.** Draw after movement and
   step-counter bookkeeping (DoomWiki A_Chase prose order,
   "Finally"). WAKE best of the three on aggregate metrics —
   sectors 163→180, kills 40→50, stuck 1490→1422, items
   95→99 — but contact later on MAP10 (259→555) and MAP22
   (457→522), and FULL collapsed **6977→3810**. Mixed WAKE
   contact plus FULL collapse; **reverted** under the
   falsification rule (round 18 isolation D precedent).
4. **Variants a and c — not run, corpus-inert by
   construction.** (a) Roll-anyway for no-sound things: no
   no-sound thing chases in the corpus (Keen/Boss Brain never
   chase), so the ladder cannot distinguish it. (c) Threshold
   byte > 252: the draw is consumed either way and the win
   only emits a cosmetic event, so playsim is identical to
   experiment 1; only audible timing would differ.

Conclusion: the documented active draw, in every placement
the plan allowed, falsifies against the corpus in the current
stack. That does not falsify the documentation — it points at
a missing compensating draw consumer elsewhere in the stream
(blood is the documented-but-unmodeled candidate) or a chase-
call cadence difference. Round 8's bundle result and round
19's isolated result now bracket the problem from both sides:
active alone collapses, active+guessed-blood collapsed, so
the blood sweep (round 20 candidate) should test blood with
and without the late-placement active draw, which had the
strongest WAKE aggregate.

## Kept

- `activeSound` registry field + documented per-monster
  presence data (vanilla chasers true; Keen/Boss Brain false;
  ID24 roster assumed true, labeled; Sovereign content
  undefined/false), inert without the draw. One new test
  (`activeSoundPresenceIsDocumentedData`).
- M6 deterministic active-sound stagger restored unchanged;
  constant audit and clean-room source log updated.

## Verification

- Suite **190/190** (189 + 1 new active-sound data test),
  manual kotlinc + JUnit Platform Console, TMPDIR in
  workspace. Gradle test remains laptop/CI leg.
- **E1M1 hash unchanged** `5eefbb22…` tic 1244, HP 100,
  kills 5/17, levelComplete, replay match.
- Final ladder identical to baseline: FULL deaths
  739/253/1659/604/922/1817/473/510, eight-death **6977**;
  WAKE/PLAYER_ONLY identical. Report this file; QA
  `docs/qa/runs/2026-12-15_d5round19.json`; constant audit
  updated. No WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 19 isolated the one fully
documented draw form left and it falsified in every placement;
the corpus is exactly where round 18 left it, with the
active-sound data now in the registry for the next round.

Next impact order: blood draw-count sweep N=1/2/3 + puff
parity (assumed, demo-evidence inference), tested with and
without late-placement active draw; bbox support form itself
(which lines/sectors count toward footprint floor), judged
PLAYER_ONLY/WAKE; spawn-draw form only with new documentation;
steering bend rate needs a corpus that survives to a revenant
shot.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
