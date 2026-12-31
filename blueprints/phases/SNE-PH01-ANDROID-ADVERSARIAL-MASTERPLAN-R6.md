# SNE-BP-PH01-ANDROID-003 · Round 6 test order

19 December 2026 · Draft for [PR #11](https://github.com/GhostMan612/sovereign-nodes-engine/pull/11) · [Start here](../../START-HERE.md) · [Verification](../../verification/SNE-PH01-RECONCILIATION.md)

## Baseline and invariants

[R5](https://github.com/GhostMan612/sovereign-nodes-engine/commit/8dfa96dc81a446a3daa7f34360b2344c60cd4b04) replaced MediaPlayerDeck with a pull-based OGG player and selected GothicDM MAP05 under MAP24. [R6](https://github.com/GhostMan612/sovereign-nodes-engine/commit/7586ee71dc30233dc527ced5c4b15759d8ff9a1a) changed saves, Director balance, rendering, baking and Android lifecycle code. The [R6 QA commit](https://github.com/GhostMan612/sovereign-nodes-engine/commit/a5d630e5ad9ac7c04cdbed7d5ef91c6deb001d1c) is the base of the [Q6 integration](https://github.com/GhostMan612/sovereign-nodes-engine/commit/d1e9868414ef6995ceb547dda5ce67b0ad3dfc7b). Use the [WO-R3 decisions](../../docs/phase01/swarm-r6-2026-12-19/DECISION-QUEUE.md) for the current requirements.

- Clean-room Route B. Compile the personal shell with no pack. Test the missing-pack rejection separately. Keep game payloads and signing keys private. No public flavor or import flow.
- Preserve Freedoom1 E1M1 at tic 1244, HP 100, kills 5/17, level complete and replay match `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`. R4, R5 and R6 agree on seven sampled states. Four frames changed in R5; only `shotgun-drop` changed again in R6. The local run matches all seven R6 frames. Establish a PCM reference before porting older performance changes.
- For each extended behavior, run strict and Classic controls. Compare simulation, indexed frames and relevant audio. A rejected load must preserve the running simulator, shell, audio, input and save slots.

## First fix: strict save isolation

The [Q5 diagnostic](../../docs/qa/runs/2026-12-19_wo-r3-q5-diagnostic.json) decoded a strict snapshot with one Director decision and one fired trigger. Its restored hash changed at tic 5. The clean strict continuation matched for 350 commands. The effect on existing player saves remains **UNVERIFIED**.

1. Build a synthetic three-room map beside `SaveSeamHardeningTest`. Use seed 42, skill 3, Classic settings and five forward commands. Copy the snapshot with a single `AREA_ENTERED` decision and fired trigger. Leave the zone string empty. Require identical encoded bytes and restored hashes to the clean control. Then test a nonempty zone field separately.
2. Inspect `game/SaveGame.kt:74–100,242–258,302–320,358–364,404–405` and `sim/Simulator.kt:2891–2892,3135`. The snapshot is serialized before the strict blob filter. The restored decision count enters the state hash. Keep extended Director behavior intact.
3. Test direct application to fresh strict and extended Classic simulators. Proposed behavior for incompatible data: return a typed error before mutation. Repeat with BOOM → ID24 and a changed `hellEscalates` flag. Preserve the existing seed, profile, skill and shape checks.
4. Decide the migration rule for older saves that do not record compatibility level. Validate v12/v14 fixtures on copies, match settings with the Android load candidate and check deterministic continuation.

## Production work after Q5

Core paths below are relative to `engine-core/src/main/kotlin/dev/sovereign/nodesengine/`. Android paths are relative to `app-android/android/src/main/kotlin/dev/sovereign/nodesengine/app/`.

| Order | Interface | Acceptance test |
|---|---|---|
| W3 · audio | `audio/Audio.kt:586–600,617,644–686`; `EngineHost.kt:316–333,599,743–746` | Drain a busy map, replace the simulator, then emit an elite event at index zero. Check exactly-once delivery, active elite reconstruction on load, boss release on death, intensity crossfade, focus loss, thread ownership and strict/no-catalog fallback. |
| W2 · automap | `game/Hud.kt:473,516–526`; `EngineHost.kt:91,914`; `game/StitchMask.kt:97–106,204,286–290` | Bind only validated clusters. Test E1M4→E1M5 origin entry and bounds, secrets with Computer Area Map, reveal memory after death, and release IDDT with taint and origin/secret protection. Preserve single-map output. Require geometry, budget, int16 span, sound blocking and REJECT audits for E1M7→E1M8. Keep silhouette vistas independent. |
| W1 · arena | `core/ArenaPadProduction.kt:22,74–84`; `game/DemoApk.kt:336–343`; `core/ArenaPad.kt:454–529` | Use synthetic permissions. Test step-on, co-op hold, 2–5 dynamic waves, success and retreat saved in transit, and exactly one reward. Persist APAD1. Keep 3110–3112 outside the 3101–3109 activation guard. Deny activation without verified author text. |
| Campaign and presentation | `game/CampaignProgress.kt:124–155`; `core/DirectorZones.kt:607`; `game/DemoApk.kt:24` | Verify `Undiscovered`, no trial discovery, unlock on campaign completion or all seven discoveries, Bad Dream as sole nested secret, 32 named elites, NG+2 stacking and the exact splash/icon line `©2026 Toxic Creationz`. |

## Hardware and remaining decisions

`EngineHost.kt:723–792` discards remaining accumulated time at the four-tic limit. `MainActivity.kt:397–405,425–458` presents tier and mode. Measure effective resolution, discarded time and presented frames separately. Require a signed, aligned personal release, cold title under three seconds, RETRO auto/governor and 2,100 ±2 simulation tics per 60 active seconds with no discarded active debt. Include touch-only play, audio focus, pause/resume, process restart/load and E1M1→E1M2 carryover.

Phase A: BLU B160V with Freedoom1. After A passes, Phase B adds OP1 on BLU. After B, repeat on Moto G 2025. Preserve slots and signing identities. File a [D15 record](../../docs/qa/README.md) naming the tested integration, then check all four jobs on the final PR head.

Open: Q11 trial-door presentation, UD01 playtest, ID24 alias order, UD02 placement, Director feel, SVUL assets and harness policy. Demo synchronization remains 0/8. Hardware, distribution and independent acceptance remain open.
