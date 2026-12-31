# Decision queue — Round 6 (19 Dec 2026)

Baseline: [R6 QA](../../qa/runs/2026-12-19_swarm-r6.json) at `a5d630e`
records `7586ee7` (537 tests; corpus 0/8). WO-R3 (19 Dec 2026)
takes precedence over conflicting defaults in the [R5 queue](../swarm-r5-2026-12-19/DECISION-QUEUE.md).
The following are requirements. Implementation and device evidence remain separate.

## WO-R3 decisions and checks

| Call | Requirement | Remaining check |
|---|---|---|
| Q6a | Proprietary; all rights reserved. See [LICENSE](../../../LICENSE). | Keep signing and distribution under operator control. |
| Q6b | Glenn publishes the workflow. Require `hygiene-and-cleanroom`, `jvm-suite`, `python-tools` and `android-compile` green on the exact final PR #11 head. No exception. | Check again after any follow-up commit. |
| Q21 | Signed personal release on BLU B160V with Freedoom1, then BLU with OP1 only after Phase A passes, then Moto G 2025. | Record hardware results and D15 lineage. |
| Q5/Q22/Q36 | Save compatibility level and settings. Strip director decisions, triggers, zone state and extensions under VANILLA_STRICT. | Test round-trip, legacy handling and failed loads without changing the session. |
| Q8–Q10 | Trials grant no discovery. Unlock on campaign completion or all seven found. Bad Dream is the only nested secret. Display sealed entries as `Undiscovered`. | Verify progression and chapter selection. |
| Q12–Q16 | Computer Area Map keeps secrets hidden. Retain revealed lines on death-restart. Release IDDT taints the run and respects origin/secret masks. Use sky/silhouette vistas. | Test the active cluster. Attempt E1M7→E1M8 physical graft only after geometry, budget, int16, sound-block and REJECT audits. |
| Q17/Q37 | Intensity crossfades Hodges and classic. Awake, live bosses and named elites engage the boss tier. | Check release on death, load and map changes, OGG thread ownership and strict/no-catalog fallback. |
| Q18/Q23/Q35 | Dwango5 MAP01 scales from two to five waves by power score. Require verified author text. | Test transit, co-op hold and APAD1 persistence. Preserve the 3101–3109 activation guard. |
| Q19/Q32 | Keep all 32 proposed named elites, brutal-but-fair defaults and NG+2 dual grafts. | Verify roster and stacking; playtest tuning separately. |
| Q20 | Splash and icon: `©2026 Toxic Creationz`. | Check UI and asset metadata. |

Q11 (Garrison, Geryon and Black Tower trial doors) remains open and
non-blocking. Q28 (Glenn's UD01 playtest) remains open.

## New / reopened by Round 6

| # | Decision | Default shipped | Blocks |
|---|---|---|---|
| Q30 | ID24 Legacy alias order 3007=Ghoul…3014=Tyrant Boss2 assumed sequential | shipped gated ID24-only | Legacy-build confirm |
| Q31 | UD02 MAP02 slot + campaign placement; secret A validator-only, bot died once in crypt | source landed, unplaced | campaign order, playtest |
| Q32 | Director retune feel (sim-derived on synthetic archetypes, not measured maps); Sovereign species in wave pool; carry wiring (F8, capped 100, unconsumed) | tuned constants shipped | playtest verdict |
| Q33 | SVUL thing-3113/SVULSW01 gates; ANIMATED/SWITCHES Boom lumps have no engine parser; music unauditioned | spec/source landed, unwired | bake wiring |
| Q34 | Harness fsync policy + torn-tail recovery; dashboard Space round-lifecycle repair + baseline update | v0.4.1 shipped, policy unchanged | Space-side work |
| Q35 | MegaDooM spec `--pads` has no `--pad-txt` counterpart (fail-closed deny) | unchanged | pads-via-spec packs |
| Q36 | Save strictness: hand-edited SNSV/seam saves may now reject; demo encode throws on unrepresentable input | shipped (encoder saves unaffected) | host caller audit |
| Q37 | SovereignOggDeckPlayer thread confinement (start/stop/gain vs audio thread) unreviewed | shipped R5, B07 lock not ported | device proof |

## Resolved in Round 6 (shipped, do not re-ask)

| Item | Resolution |
|---|---|
| R5 lane09 MegaDooM flag-skip | Spec-eval fix + headless bake integrated on Glenn go-ahead; anchor reproduced |
| ANIMATED_PREFIX references | Retired R5; B05/B02 ported to per-prefix `ANIMATED_FRAMES` counts |
| MediaPlayerDeck lock (B07) | Moot — file deleted R5; section dropped, not resurrected |
| Harness v0.4.1 apply state (prep flag) | Verified clean in separate check, applied, 51/51 |
