# Sovereign Nodes Engine · Phase 01

**Current state (R19, base `2b5fbf0`, draft PR #11):**
E1M4+E1M5 cluster preparation/routing integrated. JVM suite
**666/666** (656 + 10 ClusterPreparation tests), Python
**111/111** (corpus-oracle 58 + QA 43 + scripts 10), E1M1
anchor `5eefbb22…` tic 1244 replay match, D5 FULL **10823
parked**, corpus **0/8 — demo-sync NOT claimed**,
production_sources 65. Both campaign clusters now prepare
and route: opening E1M1–E1M3 + rejoin E1M4+E1M5
(`SeamCaller.campaignClusterSpecs`/`routeStartPrepared`
fail-closed, `EngineHost.seamHosts` per-spec sessions,
`prepareCampaignClusters` independently fail-closed,
`enterSeamNext` builds the rejoin lump on E1M4 arrival via
opening exit or E1M9 secret return, cluster-save load
resolves either lump, SNSV untouched); E1M9 secret singleton
excluded by design. Real-pack graft/menu acceptance (incl.
OP1-E1M4-E1M5 graft + boot cost ×2) + device remain
**UNTESTED** (laptop bake → BLU B160V → Moto G 2025 owed).
R19 lane02 latch fix flag-excluded untouched (flag
`call_01a293018810776db3e933ee5217f9c5`; resume needs
Glenn's go-ahead naming that call). Python bake verifier
duplicate-key last-wins follow-up still open (fail-closed
direction).
**Q5 is fixed (R7):** strict save isolation, SNSV v15, Director
state stripped/rejected inert — the Q5 diagnostic record below is
historical evidence, not an open failure. No BYO/import/SAF:
personal baked build straight to menu is the only path.

| Start with | Where to look |
|---|---|
| Latest status | [R19 status](docs/phase01/swarm-r19-2026-12-20/STATUS-ROUND19-2026-12-20.md) · [R18 status](docs/phase01/swarm-r18-2026-12-20/STATUS-ROUND18-2026-12-20.md) · [R17 status](docs/phase01/swarm-r17-2026-12-20/STATUS-ROUND17-2026-12-20.md) · [R16 status](docs/phase01/swarm-r16-2026-12-20/STATUS-ROUND16-2026-12-20.md) · [R15 status](docs/phase01/swarm-r15-2026-12-20/STATUS-ROUND15-2026-12-20.md) · [R14 status](docs/phase01/swarm-r14-2026-12-20/STATUS-ROUND14-2026-12-20.md) · [R13 status](docs/phase01/swarm-r13-2026-12-20/STATUS-ROUND13-2026-12-20.md) · [R12 status](docs/phase01/swarm-r12-2026-12-20/STATUS-ROUND12-2026-12-20.md) · [R11 status](docs/phase01/swarm-r11-2026-12-19/STATUS-ROUND11-2026-12-19.md) · [R11 prep](docs/phase01/swarm-r11-2026-12-19/STATUS-ROUND11-PREP-2026-12-19.md) · [R10 status](docs/phase01/swarm-r10-2026-12-19/STATUS-ROUND10-2026-12-19.md) · [R9 status](docs/phase01/swarm-r9-2026-12-19/STATUS-ROUND9-2026-12-19.md) |
| QA records (D15) | [QA rules + head rule](docs/qa/README.md) · [R19 run](docs/qa/runs/2026-12-20_swarm-r19.json) · [R18 run](docs/qa/runs/2026-12-20_swarm-r18.json) · [R17 run](docs/qa/runs/2026-12-20_swarm-r17.json) · [R16 run](docs/qa/runs/2026-12-20_swarm-r16.json) · [R15 run](docs/qa/runs/2026-12-20_swarm-r15.json) · [R14 run](docs/qa/runs/2026-12-20_swarm-r14.json) · [R13 run](docs/qa/runs/2026-12-20_swarm-r13.json) · [R12 run](docs/qa/runs/2026-12-20_swarm-r12.json) · [R11 run](docs/qa/runs/2026-12-19_swarm-r11.json) · [R10 run](docs/qa/runs/2026-12-19_swarm-r10.json) · [R9 run](docs/qa/runs/2026-12-19_swarm-r9.json) · [R11 template](docs/qa/qa-template-round11.json) |
| Q5 history (fixed R7) | [Q5 diagnostic (historical)](docs/qa/runs/2026-12-19_wo-r3-q5-diagnostic.json) · [R7 status](docs/phase01/swarm-r7-2026-12-19/STATUS-ROUND7-2026-12-19.md) |
| Trace the state | [SaveCodec](engine-core/src/main/kotlin/dev/sovereign/nodesengine/game/SaveGame.kt) · [Simulator](engine-core/src/main/kotlin/dev/sovereign/nodesengine/sim/Simulator.kt) |

## Build and review

Use JDK 21 and the checked-in Gradle wrapper. Run `./gradlew test` (Windows: `gradlew.bat test`) with the JVM placeholder in place. The [workflow](.github/workflows/ci.yml) compiles the Android shell separately, checks packaging order for both personal variants and confirms that missing assets block packaging.

Before merging [PR #11](https://github.com/GhostMan612/sovereign-nodes-engine/pull/11): all four jobs (`hygiene-and-cleanroom`, `jvm-suite`, `python-tools`, `android-compile`) green on the final head, independent review (builder ≠ reviewer), and Glenn's merge call. Derive QA numbers with `python3 tools/qa/review_packet.py counts` — never hand-count — and file the D15 QA JSON in the follow-up commit naming the integration head (see `docs/qa/README.md`).

Hardware acceptance requires a signed personal release: BLU B160V with Freedoom1, then BLU with OP1 after Phase A passes, then Moto G 2025. Record the tested integration in a [D15 follow-up](docs/qa/README.md).

Follow the [clean-room protocol](docs/clean-room/PROTOCOL.md). Keep game data, personal packs, device captures, saves and signing material outside version control. The [license](LICENSE) covers the original project work.
