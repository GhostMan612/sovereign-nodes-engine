# Android Laptop/Device Leg (M4-8, updated M11)


> **R21 refresh:** follow `DEVICE-ACCEPTANCE-708B6D2.md` for the current leg (head `708b6d2`, suite 667/667, SDK **35** not 36, bake-pack before template swap, Freedoom bake → BLU → official/Op1 → Moto G, seam-cluster checks). Sections below predate Op1/perf/seam integration; SDK-36 and swap-before-bake steps are stale.
Honest state: the Android shell in `app-android/android/` is
code-complete (Compose menus incl. trophy case, SurfaceView indexed
blit at modern display viewports with integer upscale/aspect
correction, baked pack only (no BYO/import/SAF), gesture pads, gamepad/keyboard/mouse
to TicCmd, DataStore settings incl. display, lifecycle pause,
audio focus) but **not compiled**: the build VM has no Android SDK
and no APK was produced. Nothing here is claimed verified until
these steps run on Glenn's Latitude / devices.

## Build (Latitude, Windows 11 + WSL2 Ubuntu 24.04 or Android Studio)

```bash
# 1. Android SDK: install command-line tools, then:
sdkmanager "platforms;android-36" "build-tools;36.0.0" "platform-tools"
export ANDROID_HOME=$HOME/Android/Sdk   # adjust to install path

# 2. Switch app-android from JVM placeholder to Android module:
cd ~/workspace/repos/sovereign-nodes-engine   # or laptop clone
git checkout feat/phase01-m0-kotlin-doom-scaffold
cp app-android/android/build.gradle.kts.template app-android/build.gradle.kts

# 3. Unit tests + personal baked debug APK (sole variant; the
#    former public flavor / SAF import path is removed, Glenn
#    locked 15 Dec 2026). Bake the pack first (see UltraDooM
#    section below) or verifyPersonalPack fails closed:
./gradlew test
./gradlew :app-android:assemblePersonalDebug

# 4. R8 release + 16 KB alignment check (pure Kotlin, no .so;
#    zip alignment must still verify):
./gradlew :app-android:assemblePersonalRelease
zipalign -c -P 16 -v 4 \
  app-android/build/outputs/apk/personal/release/app-personal-release-unsigned.apk
```

Notes: root `build.gradle.kts` declares only the Kotlin JVM plugin;
the Android module template declares AGP 8.7.3 + Kotlin Android
2.2.10 + Compose compiler. If Gradle plugin resolution needs the
AGP/Kotlin-Android plugins in the version catalog instead, move the
versions there — do not change engine modules. minSdk 26,
targetSdk/compileSdk 36, applicationId `dev.sovereign.nodesengine`.
Release build type: R8 minify + shrinkResources +
`android/proguard-rules.pro`; legacy JNI packaging off.

## Device acceptance (Moto G 5G 2025 Android 16, BLU View 5)

```bash
adb install -r app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
adb shell am start -n dev.sovereign.ultradoom/dev.sovereign.nodesengine.app.MainActivity
```

Checklist:
- [ ] Title -> menu -> NEW GAME -> skill -> E1M1 plays from the baked pack (no picker/import anywhere; missing pack = fatal screen)
- [ ] Gesture pads: left stick move/strafe, right drag look, FIRE/USE held (not toggled), weapon/map buttons; gamepad sticks + triggers; keyboard WASD
- [ ] Display modes cycle RETRO/HD640/HD960/NATIVE; widescreen Hor+ (no vert crop); Classic retro default, Continuous modern; strict 320x200; settings persist across restart (DataStore)
- [ ] Frame budget per mode on Moto G + BLU (record ms/frame; auto-downgrade after sustained >16.7 ms); interpolation smoothness + input latency feel
- [ ] Status bar anchored in widescreen; automap full-bleed; trophy case from main menu
- [ ] Pause/resume (home button) with no sim jump; rotation keeps state; audio focus loss/gain
- [ ] Quicksave/quickload restore exact position/health
- [ ] E1M1 exit -> intermission -> E1M2 with shotgun carried
- [ ] Frame rate: 35 tics/sec sustained, no catch-up spiral after pause

Report results back for the QA D15 record; failures are bugs against
M11, not silently waived.

## UltraDooM demo APK (WO-D1..D6, 15 Dec 2026)

Personal flavor is now the UltraDooM demo: baked pack, no SAF/BYO,
splash (C) 2026 -> title -> NEW/LOAD/SAVE/SETTINGS/DEMO/QUIT menu,
attract recorded playthrough, settings persist, QUIT exits.
applicationId `dev.sovereign.ultradoom`, version `0.1.0-demo`.

```bash
git checkout feat/phase01-m0-kotlin-doom-scaffold
cp app-android/android/build.gradle.kts.template app-android/build.gradle.kts
# Bake (Freedoom first; official WAD = same command, Glenn's file):
scripts/bake-demo-pack.sh ~/path/to/freedoom1.wad
./gradlew test
./gradlew :app-android:assemblePersonalDebug   # verifyPersonalPack gate
adb install -r app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
adb shell am start -n dev.sovereign.ultradoom/dev.sovereign.nodesengine.app.MainActivity
```

Acceptance: icon UltraDooM; splash copyright -> title <3s, no picker;
every menu item by touch; NEW GAME skill -> E1M1 playable to exit;
idle 15s attract completes, tap exits; SAVE pause -> kill -> LOAD exact;
SETTINGS survive restart; QUIT exits to launcher; airplane mode run;
record APK size/sha256 + frame budget in QA D15 JSON.
Baked assets are git-ignored and must never be committed.
