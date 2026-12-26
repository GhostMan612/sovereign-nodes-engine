# UltraDooM Demo APK D1-D5 (15 Dec 2026)

Glenn scope: personal/private UltraDooM first, bake-in, no BYO/SAF.
WO: ultradoom-demo-apk-wo-2026-12-15.md + master plan PR #13.

## Built
- D1 bake pipeline: `scripts/bake-demo-pack.sh <wad>` records attract
  (tools-wad walk, replay match gate), writes demo.wad/attract.sntc/
  pack-manifest.json to git-ignored `app-android/src/personal/assets/`.
  Gradle `verifyPersonalPack` fail-closed on missing/hash mismatch;
  `EngineHost.loadBakedPack` re-verifies in-app, fatal screen on
  failure, never a picker. Personal flavor applicationId
  `dev.sovereign.ultradoom`, version `0.1.0-demo`, BuildConfig flavor.
- D2 identity: UltraDooM label, original adaptive icon (red U, no id
  art), splash theme + in-engine SPLASH phase, copyright line single
  constant `UltraDooM.COPYRIGHT_LINE` "(C) 2026 Toxic Creationz. All
  rights reserved." (holder placeholder, Glenn confirms), title
  fallback ULTRADOOM.
- D3 menus: NEW/LOAD/SAVE/SETTINGS/DEMO/QUIT, LOAD/SAVE slot menus
  (quicksave + 3, labels map/skill/empty/corrupt), pause menu
  RESUME/SAVE/SETTINGS/QUIT TO TITLE, QUIT confirm -> finish(),
  touch tap rows via shared MenuGeometry, no dead buttons
  (SAVE w/o game = toast). Fullscreen demo screen, pads only in play.
- D4 attract: recorded SNTC playthrough in-engine, DEMO menu item +
  15s title idle, any input -> title. Freedoom E1M1 attract verified
  headless: 1244 tics, kills 5/17, HP 100, final hash
  5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8,
  replay match=true (anchor unchanged).
- D5 settings: music/SFX/display/skill/touch-opacity rows, LEFT/RIGHT
  + tap, applied live, DataStore persisted on every change, reloaded
  at start.

## Verification
- JVM suite 198/198 (core 151 incl. 5 new DemoApkTest, vanilla 34,
  ext 8, tools 5), manual kotlinc + JUnit Console, TMPDIR workspace.
- Android: code-complete only, NOT compiled (no SDK on VM). D6 laptop
  leg in ANDROID-LAPTOP-LEG.md: bake, gradlew test,
  assemblePersonalDebug, adb install, Moto acceptance checklist.
- No WAD/music/demo bytes in git; baked assets git-ignored.
- Clean-room: original icon/text/code; Freedoom workspace-only.

## Open
- Copyright holder exact line (Glenn). Icon direction confirm.
- First Android compile fix loop expected on laptop.
- Official-WAD bake = same script with Glenn's WAD, second build.
Rollback: revert this commit on feat/phase01-m0-kotlin-doom-scaffold
(draft PR #11, no merge, no CI, main untouched).
