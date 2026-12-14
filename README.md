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

## Phase 01 — M1 (static renderer)
M1 adds the clean-room static renderer on the M0 branch: map lump
loader, graphics decoders (PLAYPAL/COLORMAP/textures/flats/pictures,
ID24 texture/flat interchange), fixed-point/angle math, BSP
front-to-back wall rendering with solid-segment clipping, visplane
floors/ceilings/sky, masked mid-textures, static thing sprites, and
`tools-wad render <wad> <map> <x> <y> <angle> <out.png>` headless frame
export (320x200 indexed framebuffer). Verified against synthetic
golden-frame fixtures and Freedoom 0.13.0 start views (E1M1/MAP01;
Freedoom data not committed). No movement/playsim yet (M2/M3);
app-android remains a placeholder. Verification:
`docs/phase01/M1-VERIFICATION.md`.
