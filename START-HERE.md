# Sovereign Nodes Engine · Phase 01

**Current state (R26, base `f95f41f`, draft PR #11):**
lane01 E3 cluster only integrated under Glenn go-ahead
despite flags `call_01a294f56e21755eb5505710c971d8e6` +
`call_01a2950c1689712181e841dadc50b90c`. Sixth physical
cluster E3M1+E3M2 (`OP3-E3M1-E3M2`) prepares/routes with
opening E1M1–E1M3 + rejoin E1M4+E1M5 + E1M6+E1M7 +
E2M1–E2M4 + E2M6+E2M7; stitch plan ends at E3M1+E3M2 (no
E3M3 census/seam in-repo — E3M3 not grafted, Glenn plan
change if wanted), E3M8 boss / E3M9 secret guarded
singletons, no E3 secret leg asserted. **Lane02
(secret-exit table) flag-excluded**
`call_01a2950f5daa779ca5b229a255778493` — not read/applied/
pruned, Glenn fresh go-ahead naming that flag required.
R25: fifth cluster E2M6+E2M7 + device-truth docs. R24:
Python verifier strict duplicate JSON keys, Python
**117/117** (integrator-run R26). GRAFTED status surface
(R22): `SeamHost` statusLine/logLine/statusLines fail-closed
formatter, `Hud.drawSeamStatus` menu strip (y≥178, cap 3 —
4th/5th/6th cluster lines are log/debug-HUD only, strip
redesign follow-up), `EngineHost.seamStatusLines` + `Log.i`
seam-status, `MainActivity` debug-HUD readout. JVM suite
**711/711** (698 + 13 R26 tests, integrator-run), E1M1
anchor `5eefbb22…` tic 1244 replay match (not re-run; no
playsim diff), D5 FULL **10823 parked**, corpus **0/8 —
demo-sync NOT claimed**, production_sources 65; SNSV
untouched. Pre-existing `CampaignMaps.secretExitTarget` vs
stitch-plan secret-host inconsistency flagged, not changed
(Glenn call; lane02 above). Device acceptance package:
`docs/phase01/DEVICE-ACCEPTANCE-708B6D2.md` (extend to six
clusters incl. OP3-E3M1-E3M2 + status-surface
legibility/logcat at bake time). Real-pack graft/menu
acceptance (incl. six-cluster graft + boot cost ×6,
mid-cluster save/load, E1M8 boss-death exit, E2M5 host
exit) + R26-head device remain **UNTESTED** (laptop bake →
BLU B160V → Moto G 2025 owed).
Device truth: Glenn screenshot 20 Dec 2026 14:05 CST shows
a current build running on device (tier=STANDARD,
mode=RETRO, DEMO, HUD 50/100) with all four shown clusters
HOST-DRIVEN FALLBACK — GRAFT DENIED (OP1-E1M1-E1M3
reasons=2, OP1-E1M4-E1M5 reasons=1, OP2-E1M6-E1M7
reasons=1, OP2-E2M1-E2M4 reasons=3): fail-closed fallback
proven on device, physical graft NOT yet accepted on a
real pack; denial-reason detail/fix is the next device
lane. Earlier APK WAS installed and tested by Glenn — the
joystick/button layout and the Doomguy-photo start/escape
menu were configured from that device testing, and the BLU
load was slow/choppy on 16 Dec 2026
(`docs/phase01/BLU-LOWEND-LAYOUT-PERF.md`). Changes since
the screenshot build, including the R26 head, are
device-UNTESTED.
Other Python JSON (`tools/qa`, `tools/corpus-oracle`) and
Kotlin nested-manifest duplicates remain last-wins
(fail-closed direction; follow-up lanes if wanted).
**Q5 is fixed (R7):** strict save isolation, SNSV v15, Director
state stripped/rejected inert — the Q5 diagnostic record below is
historical evidence, not an open failure. No BYO/import/SAF:
personal baked build straight to menu is the only path.

| Start with | Where to look |
|---|---|
| Latest status | [R26 status](docs/phase01/swarm-r26-2026-12-20/STATUS-ROUND26-2026-12-20.md) · [R25 status](docs/phase01/swarm-r25-2026-12-20/STATUS-ROUND25-2026-12-20.md) · [R24 status](docs/phase01/swarm-r24-2026-12-20/STATUS-ROUND24-2026-12-20.md) · [R23 status](docs/phase01/swarm-r23-2026-12-20/STATUS-ROUND23-2026-12-20.md) · [R22 status](docs/phase01/swarm-r22-2026-12-20/STATUS-ROUND22-2026-12-20.md) · [R21 status](docs/phase01/swarm-r21-2026-12-20/STATUS-ROUND21-2026-12-20.md) · [R20 status](docs/phase01/swarm-r20-2026-12-20/STATUS-ROUND20-2026-12-20.md) · [R19 status](docs/phase01/swarm-r19-2026-12-20/STATUS-ROUND19-2026-12-20.md) · [R18 status](docs/phase01/swarm-r18-2026-12-20/STATUS-ROUND18-2026-12-20.md) · [R17 status](docs/phase01/swarm-r17-2026-12-20/STATUS-ROUND17-2026-12-20.md) · [R16 status](docs/phase01/swarm-r16-2026-12-20/STATUS-ROUND16-2026-12-20.md) · [R15 status](docs/phase01/swarm-r15-2026-12-20/STATUS-ROUND15-2026-12-20.md) · [R14 status](docs/phase01/swarm-r14-2026-12-20/STATUS-ROUND14-2026-12-20.md) · [R13 status](docs/phase01/swarm-r13-2026-12-20/STATUS-ROUND13-2026-12-20.md) · [R12 status](docs/phase01/swarm-r12-2026-12-20/STATUS-ROUND12-2026-12-20.md) · [R11 status](docs/phase01/swarm-r11-2026-12-19/STATUS-ROUND11-2026-12-19.md) · [R11 prep](docs/phase01/swarm-r11-2026-12-19/STATUS-ROUND11-PREP-2026-12-19.md) · [R10 status](docs/phase01/swarm-r10-2026-12-19/STATUS-ROUND10-2026-12-19.md) · [R9 status](docs/phase01/swarm-r9-2026-12-19/STATUS-ROUND9-2026-12-19.md) |
| QA records (D15) | [QA rules + head rule](docs/qa/README.md) · [R26 run](docs/qa/runs/2026-12-20_swarm-r26.json) · [R25 run](docs/qa/runs/2026-12-20_swarm-r25.json) · [R24 run](docs/qa/runs/2026-12-20_swarm-r24.json) · [R23 run](docs/qa/runs/2026-12-20_swarm-r23.json) · [R22 run](docs/qa/runs/2026-12-20_swarm-r22.json) · [R21 run](docs/qa/runs/2026-12-20_swarm-r21.json) · [R20 run](docs/qa/runs/2026-12-20_swarm-r20.json) · [R19 run](docs/qa/runs/2026-12-20_swarm-r19.json) · [R18 run](docs/qa/runs/2026-12-20_swarm-r18.json) · [R17 run](docs/qa/runs/2026-12-20_swarm-r17.json) · [R16 run](docs/qa/runs/2026-12-20_swarm-r16.json) · [R15 run](docs/qa/runs/2026-12-20_swarm-r15.json) · [R14 run](docs/qa/runs/2026-12-20_swarm-r14.json) · [R13 run](docs/qa/runs/2026-12-20_swarm-r13.json) · [R12 run](docs/qa/runs/2026-12-20_swarm-r12.json) · [R11 run](docs/qa/runs/2026-12-19_swarm-r11.json) · [R10 run](docs/qa/runs/2026-12-19_swarm-r10.json) · [R9 run](docs/qa/runs/2026-12-19_swarm-r9.json) · [R11 template](docs/qa/qa-template-round11.json) |
| Q5 history (fixed R7) | [Q5 diagnostic (historical)](docs/qa/runs/2026-12-19_wo-r3-q5-diagnostic.json) · [R7 status](docs/phase01/swarm-r7-2026-12-19/STATUS-ROUND7-2026-12-19.md) |
| Trace the state | [SaveCodec](engine-core/src/main/kotlin/dev/sovereign/nodesengine/game/SaveGame.kt) · [Simulator](engine-core/src/main/kotlin/dev/sovereign/nodesengine/sim/Simulator.kt) |

## Build and review

Use JDK 21 and the checked-in Gradle wrapper. Run `./gradlew test` (Windows: `gradlew.bat test`) with the JVM placeholder in place. The [workflow](.github/workflows/ci.yml) compiles the Android shell separately, checks packaging order for both personal variants and confirms that missing assets block packaging.

Before merging [PR #11](https://github.com/GhostMan612/sovereign-nodes-engine/pull/11): all four jobs (`hygiene-and-cleanroom`, `jvm-suite`, `python-tools`, `android-compile`) green on the final head, independent review (builder ≠ reviewer), and Glenn's merge call. Derive QA numbers with `python3 tools/qa/review_packet.py counts` — never hand-count — and file the D15 QA JSON in the follow-up commit naming the integration head (see `docs/qa/README.md`).

Current-head hardware acceptance requires a signed personal release: BLU B160V with Freedoom1, then BLU with OP1 after Phase A passes, then Moto G 2025. Run [the device acceptance package at `708b6d2`](docs/phase01/DEVICE-ACCEPTANCE-708B6D2.md) (seam-cluster modes, latch spot-check, Q5/Q32). Record the tested integration in a [D15 follow-up](docs/qa/README.md).

Follow the [clean-room protocol](docs/clean-room/PROTOCOL.md). Keep game data, personal packs, device captures, saves and signing material outside version control. The [license](LICENSE) covers the original project work.
