# Android Laptop/Device Leg (M4-8)

Honest state: the Android shell in `app-android/android/` is
code-complete (Compose menus, SurfaceView indexed-framebuffer blit
with PLAYPAL palette shifts, SAF WAD import to `filesDir/wads/`,
touch overlay, gamepad/keyboard/mouse to TicCmd, DataStore settings,
lifecycle pause with accumulator reset) but **not compiled**: the
build VM has no Android SDK and no APK was produced. Nothing here is
claimed verified until these steps run on Glenn's Latitude / devices.

## Build (Latitude, Windows 11 + WSL2 Ubuntu 24.04 or Android Studio)

```bash
# 1. Android SDK: install command-line tools, then:
sdkmanager "platforms;android-36" "build-tools;36.0.0" "platform-tools"
export ANDROID_HOME=$HOME/Android/Sdk   # adjust to install path

# 2. Switch app-android from JVM placeholder to Android module:
cd ~/workspace/repos/sovereign-nodes-engine   # or laptop clone
git checkout feat/phase01-m0-kotlin-doom-scaffold
cp app-android/android/build.gradle.kts.template app-android/build.gradle.kts

# 3. Build public flavor debug APK (Freedoom + import wizard):
./gradlew :app-android:assemblePublicDebug

# 4. Personal flavor (owner's own WADs only, never committed/shared):
./gradlew :app-android:assemblePersonalDebug
```

Notes: root `build.gradle.kts` declares only the Kotlin JVM plugin;
the Android module template declares AGP 8.7.3 + Kotlin Android
2.2.10 + Compose compiler. If Gradle plugin resolution needs the
AGP/Kotlin-Android plugins in the version catalog instead, move the
versions there — do not change engine modules. minSdk 26,
targetSdk/compileSdk 36, applicationId `dev.sovereign.nodesengine`.

## Device acceptance (Moto G 5G 2025 Android 16, BLU View 5)

```bash
adb install -r app-android/build/outputs/apk/public/debug/app-public-debug.apk
adb shell am start -n dev.sovereign.nodesengine/dev.sovereign.nodesengine.app.MainActivity
```

Checklist:
- [ ] Title -> menu -> chapter -> skill -> E1M1 plays (import freedoom1.wad via SAF first)
- [ ] Touch move/look/fire/use/weapon; gamepad sticks + triggers; keyboard WASD
- [ ] Status bar + face + palette flash on damage; Tab/button automap
- [ ] Pause/resume (home button) with no sim jump; rotation keeps state
- [ ] Quicksave/quickload buttons restore exact position/health
- [ ] E1M1 exit -> intermission -> E1M2 with shotgun carried
- [ ] Frame rate: 35 tics/sec sustained, no catch-up spiral after pause

Report results back for the QA D15 record; failures are bugs against
M4-8, not silently waived.
