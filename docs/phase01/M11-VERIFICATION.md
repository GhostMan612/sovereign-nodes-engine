# M11 Verification — Android Hardening + Modern Display (Phase 01)

**Date:** 14 Dec 2026 · **Code commit:** `0255af3` on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no CI, unmerged;
main `fef4d04` untouched)
**Authorization:** Glenn 14 Dec 2026 10:07 CST "Build M11: Android
hardening + modern display"; execution-risk flag covered by his
10:10 CST go-ahead naming the step. Display spec: Glenn-approved
modern display modes spec 14 Dec 2026 (roadmap M11 addendum).
**Routing:** Codex Brain INDEX (game-engine indexed-rasterizer /
deterministic-playsim / fps-input nodes, 16 KB alignment node).
**Clean-room:** display/presentation math is standard; no Doom
source consulted (source log M11 entry). Freedoom workspace-only.

## Built

- **Parameterized renderer** (`render/Renderer.kt`): viewport
  width/height/focal/horizon replace every 320/200 assumption (BSP
  clip, visplanes, drawsegs, sprites, sky). Focal scales with height
  (vertical FOV constant), extra width is Hor+. At 320x200 the
  constants are exactly M1's (focal 160, horizon 100).
- **Display core** (`render/Display.kt`, new): modes
  RETRO 320x200 / HD640 / HD960 / NATIVE (pixel-capped 1280x800);
  `DisplaySettings.effective()` — VANILLA_STRICT always retro, no
  interpolation/widescreen; Classic retro default, explicit user
  override beats Classic, never strict; Continuous/Power Fantasy
  modern default. Widescreen Hor+ viewport selection, integer
  upscale + 4:3 aspect-correction presentation layout, frame-budget
  downgrade decision, camera interpolation (shortest-path angle),
  overlay scaler + anchored status bar.
- **HUD/automap/trophies:** status bar + SBARDEF anchored into
  modern viewports (bar scaled by height, centered, sides stay 3D);
  automap full-bleed; trophy case screen (`Screens.drawTrophyCase`,
  11 champions + 21 wardens, paged) wired as `GamePhase.TROPHIES`
  from the campaign main menu.
- **Genealogy director wired** (`sim/Simulator.kt`): optional
  `genealogyState` constructor input; deterministic M10 plan
  partitioned across trigger types (Wardens on chapter entry),
  first firing of each trigger spends its partition instead of the
  campaign prototype wave; recorded in `directorDecisions` so
  saves/replays reproduce. Null state = bit-identical M10.
  Strict/Classic inert via the existing director gate.
- **Gesture pads** (`core/InputGestures.kt`, new): virtual stick
  (deadzone, unit-circle clamp), look drag, press/release buttons —
  pure logic normalized to ticcmd ranges; Android multi-pointer
  `GesturePadView` (left stick / right look) + Compose press
  buttons replace the M4 toggle zones.
- **SAF import wizard** (`game/ImportWizard.kt`, new): validate ->
  classify (kind/game mode/maps/chapter hint) -> install plan
  (sanitized, duplicate-renaming) with typed errors; Android host
  installs into `filesDir/wads/` and reports classification.
- **Android shell:** dynamic-size SurfaceView blit with core
  presentation layout + smoothing toggle, surface-size viewport
  selection, render interpolation from accumulator alpha, sustained
  slow-frame auto-downgrade, DataStore display settings, display
  mode cycle button, genealogy state host field. Lifecycle/audio
  focus unchanged from M5/M6.
- **Template:** versionName 0.11.0-m11, R8 minify + shrinkResources
  + `proguard-rules.pro`, legacy JNI packaging off (pure Kotlin, no
  .so; 16 KB zip-alignment check in laptop leg).
- **Tools:** `tools-wad render ... [WxH]` viewport argument.
- **Laptop leg** (`docs/phase01/ANDROID-LAPTOP-LEG.md`) updated:
  gradle test, flavors, R8 release + zipalign, device checklist
  (gestures, display modes, frame budget per mode, wizard).

## Verified

- Manual kotlinc (seeded embeddable; Gradle daemon IPC broken in VM
  sandbox), classes on tmpfs; JUnit Platform Console: **core 109,
  vanilla 33, ext 8, tools 5 = 155/155 pass, 0 failed** (M10 was
  145; +9 core DisplayTest, +1 ext genealogy-wiring test).
- **Golden 320x200 unchanged:** synthetic room/corridor/step hashes
  identical; Freedoom E1M1 start frame `b20e6db6…` identical to M1.
- **Mode renders** (Freedoom E1M1 start, eyeballed widescreen —
  crisp, Hor+ sides visible, no vert crop): 320x200 `b20e6db6…`,
  640x400 `e1162402…`, 960x600 `9700fcc5…`, 1333x600 `a6b32423…`,
  1280x800 `c8144f4d…`; center pixel identical across modes.
- **Interpolation cosmetic proof:** sim state hash identical
  before/after interpolated + modern renders.
- **Genealogy wiring:** Continuous+extended chapter entry spawns
  genealogy partition (3101-3108 only), deterministic decisions +
  hash across runs; strict and Classic spawn nothing; no-state sim
  spawns nothing on entry (M10-identical).
- **Freedoom campaign regression:** E1M1 levelComplete health 79
  kills 5/17 hash `c74e56cd…` unchanged, replay match, intermission
  `a9828c0d…`, E1M2 status `56c85ea4…`, automap `cedfcb69…`,
  save/load `ea36b2c3…` match, CAMPAIGN_OK.
- Banned-symbol scan = 0 hits.

## Honest partials / owed (labeled)

- Android shell code-complete, **not compiled** (no SDK on VM), no
  APK claim. `./gradlew test`, APK flavors, R8 release, zipalign
  16 KB, Moto G 5G 2025 + BLU View 5 acceptance (gesture feel,
  frame budget per mode, audio latency, interpolation latency) are
  the laptop/device leg — checklist in ANDROID-LAPTOP-LEG.md.
- Frame-budget cap is a pixel cap + downgrade decision function;
  real per-mode ms on device is UNVERIFIED until the leg runs.
- Named-elite in-map entity still not spawned (trophy surface +
  record hook exist; elite graft + name only, as M10).
- Menu/trophy screens overlay-scale from 320x200 authoring (nearest
  neighbor); native-resolution menu art is post-v1 polish.
- No CI; PR #11 stays draft unmerged per standing rule. License
  (Glenn), D5 demo-sync bar, CI route still owed — M12 gate.

## Risks / rollback

- Risk: Compose/Android API surface in the shell is compile-
  unverified; first laptop build may surface API mismatches in
  MainActivity/EngineHost only (core is JVM-verified).
- Rollback: revert `0255af3`; M10 head `61581df` prior verified.
  Save format unchanged (SNSV v5).
