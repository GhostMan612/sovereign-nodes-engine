# Sovereign Nodes Engine · Phase 01

**First fix: save isolation.** In a synthetic strict save, one Director decision and one fired trigger survived serialization and changed the simulation hash at tic 5. The clean control continued for 350 commands with matching hashes. Both runs reproduced the same seven failing assertions.

| Start with | Where to look |
|---|---|
| Reproduce the failure | [Q5 cases and results](docs/qa/runs/2026-12-19_wo-r3-q5-diagnostic.json) · [Existing save tests](engine-core/src/test/kotlin/dev/sovereign/nodesengine/game/SaveSeamHardeningTest.kt) |
| Trace the state | [SaveCodec](engine-core/src/main/kotlin/dev/sovereign/nodesengine/game/SaveGame.kt) · [Simulator](engine-core/src/main/kotlin/dev/sovereign/nodesengine/sim/Simulator.kt) |
| Schedule the next fixes | [Android test order](blueprints/phases/SNE-PH01-ANDROID-ADVERSARIAL-MASTERPLAN-R6.md) · [WO-R3 decisions](docs/phase01/swarm-r6-2026-12-19/DECISION-QUEUE.md) |
| Check the baseline | [R6 integration record](docs/qa/runs/2026-12-19_swarm-r6.json) · [Q6 build verification](docs/qa/runs/2026-12-19_wo-r3-q6.json) · [Reconciliation](verification/SNE-PH01-RECONCILIATION.md) |

## Build and review

Use JDK 21 and the checked-in Gradle wrapper. Run `./gradlew test` (Windows: `gradlew.bat test`) with the JVM placeholder in place. The [workflow](.github/workflows/ci.yml) compiles the Android shell separately, checks packaging order for both personal variants and confirms that missing assets block packaging.

The Q6 build passed 537 existing JVM tests and 84 Python tests locally. The ten additional Q5 diagnostics ran separately. Keep their failures open until the fixes and regression tests land together. Recheck `hygiene-and-cleanroom`, `jvm-suite`, `python-tools` and `android-compile` on the final [PR #11](https://github.com/GhostMan612/sovereign-nodes-engine/pull/11) head before merging.

After saves, test audio when the simulator changes, then stitched automaps and ArenaPad persistence. Hardware acceptance requires a signed personal release: BLU B160V with Freedoom1, then BLU with OP1 after Phase A passes, then Moto G 2025. Record the tested integration in a [D15 follow-up](docs/qa/README.md).

Follow the [clean-room protocol](docs/clean-room/PROTOCOL.md). Keep game data, personal packs, device captures, saves and signing material outside version control. The [license](LICENSE) covers the original project work.
