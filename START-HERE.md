# Sovereign Nodes Engine · Phase 01

**Current state (R16, base/head `cdb1409`, draft PR #11):**
docs/QA truth fixes only, no code change. JVM suite **643/643**
(unchanged), Python **111/111** (corpus-oracle 58 + QA 43 +
scripts 10), E1M1 anchor `5eefbb22…` tic 1244 replay match, D5
FULL **10823 parked**, corpus **0/8 — demo-sync NOT claimed**,
device **UNTESTED** (laptop bake → BLU B160V → Moto G 2025 owed).
Seam corridor host wiring + real-pack acceptance remain
**UNWIRED/UNTESTED**: R16 lane01 seam-host FLAG-STOPPED
(`call_01a292b1d2a4713b9619f4dcc347c347`), excluded untouched;
resume only on Glenn's fresh go-ahead naming that step. Push CI
run 50602545544 Maven Central 429 cleared on rerun attempt 2;
PR MERGEABLE/CLEAN, 8/8 checks pass at `cdb1409`. Python bake
verifier duplicate-key last-wins follow-up still open
(fail-closed direction).
**Q5 is fixed (R7):** strict save isolation, SNSV v15, Director
state stripped/rejected inert — the Q5 diagnostic record below is
historical evidence, not an open failure. No BYO/import/SAF:
personal baked build straight to menu is the only path.

| Start with | Where to look |
|---|---|
| Latest status | [R16 status](docs/phase01/swarm-r16-2026-12-20/STATUS-ROUND16-2026-12-20.md) · [R15 status](docs/phase01/swarm-r15-2026-12-20/STATUS-ROUND15-2026-12-20.md) · [R14 status](docs/phase01/swarm-r14-2026-12-20/STATUS-ROUND14-2026-12-20.md) · [R13 status](docs/phase01/swarm-r13-2026-12-20/STATUS-ROUND13-2026-12-20.md) · [R12 status](docs/phase01/swarm-r12-2026-12-20/STATUS-ROUND12-2026-12-20.md) · [R11 status](docs/phase01/swarm-r11-2026-12-19/STATUS-ROUND11-2026-12-19.md) · [R11 prep](docs/phase01/swarm-r11-2026-12-19/STATUS-ROUND11-PREP-2026-12-19.md) · [R10 status](docs/phase01/swarm-r10-2026-12-19/STATUS-ROUND10-2026-12-19.md) · [R9 status](docs/phase01/swarm-r9-2026-12-19/STATUS-ROUND9-2026-12-19.md) |
| QA records (D15) | [QA rules + head rule](docs/qa/README.md) · [R16 run](docs/qa/runs/2026-12-20_swarm-r16.json) · [R15 run](docs/qa/runs/2026-12-20_swarm-r15.json) · [R14 run](docs/qa/runs/2026-12-20_swarm-r14.json) · [R13 run](docs/qa/runs/2026-12-20_swarm-r13.json) · [R12 run](docs/qa/runs/2026-12-20_swarm-r12.json) · [R11 run](docs/qa/runs/2026-12-19_swarm-r11.json) · [R10 run](docs/qa/runs/2026-12-19_swarm-r10.json) · [R9 run](docs/qa/runs/2026-12-19_swarm-r9.json) · [R11 template](docs/qa/qa-template-round11.json) |
| Q5 history (fixed R7) | [Q5 diagnostic (historical)](docs/qa/runs/2026-12-19_wo-r3-q5-diagnostic.json) · [R7 status](docs/phase01/swarm-r7-2026-12-19/STATUS-ROUND7-2026-12-19.md) |
| Trace the state | [SaveCodec](engine-core/src/main/kotlin/dev/sovereign/nodesengine/game/SaveGame.kt) · [Simulator](engine-core/src/main/kotlin/dev/sovereign/nodesengine/sim/Simulator.kt) |

## Build and review

Use JDK 21 and the checked-in Gradle wrapper. Run `./gradlew test` (Windows: `gradlew.bat test`) with the JVM placeholder in place. The [workflow](.github/workflows/ci.yml) compiles the Android shell separately, checks packaging order for both personal variants and confirms that missing assets block packaging.

Before merging [PR #11](https://github.com/GhostMan612/sovereign-nodes-engine/pull/11): all four jobs (`hygiene-and-cleanroom`, `jvm-suite`, `python-tools`, `android-compile`) green on the final head, independent review (builder ≠ reviewer), and Glenn's merge call. Derive QA numbers with `python3 tools/qa/review_packet.py counts` — never hand-count — and file the D15 QA JSON in the follow-up commit naming the integration head (see `docs/qa/README.md`).

Hardware acceptance requires a signed personal release: BLU B160V with Freedoom1, then BLU with OP1 after Phase A passes, then Moto G 2025. Record the tested integration in a [D15 follow-up](docs/qa/README.md).

Follow the [clean-room protocol](docs/clean-room/PROTOCOL.md). Keep game data, personal packs, device captures, saves and signing material outside version control. The [license](LICENSE) covers the original project work.
