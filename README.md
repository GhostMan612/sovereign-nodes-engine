# Verification workspace

Store test plans and curated reports here; raw logs and binaries remain local/ignored. Each result must specify hardware, OS, source commit, command, settings, actual output and reproducibility limits.

## Phase 01 — M0 (pure-Kotlin Doom engine, clean-room)

Glenn authorized Phase 01 on 13 Dec 2026: a pure-Kotlin, ID24-native
Doom engine built clean-room from format documentation (see
`docs/clean-room/PROTOCOL.md`). M0 is the scaffold: Gradle modules
`engine-core` (WAD parser, registries, campaign data, director
interfaces), `engine-vanilla`, `engine-ext`, `tools-wad`, and an
`app-android` placeholder (no Android SDK on the build VM yet — no APK).
No renderer or gameplay yet; that is M1+. Build: `./gradlew test`
(JDK 21). Verification: `docs/phase01/M0-VERIFICATION.md`.
