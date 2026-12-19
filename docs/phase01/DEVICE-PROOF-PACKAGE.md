# Device Proof Package — D5 parked, playable/device pivot (18 Dec 2026)


> **Superseded for device leg by `DEVICE-PACKAGE-R2.md`** (base `31b1fb9`, suite 263, Op1 pack wired, BLU-smooth-first order). Below is the 18 Dec record at `20347297`/suite 209; its "Op1 not wired" gap is closed in code, device proof still owed.
Base: PR #11 `20347297`, D5 FULL **10823** parked, corpus **0/8,
demo-sync NOT claimed**. Personal baked build only, **no BYO/picker**
in personal flavor; official WAD/music/pack never in git/Drive.

## Verified on VM (this package)
- Production compile (44 sources, manual kotlinc, JDK 21): PASS.
- JVM suite **209/209** (200 core/vanilla/ext + 9 tools-wad).
- E1M1 anchor: tic 1244, HP 100, kills 5/17, levelComplete,
  hash `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`,
  replay match=true. Eyes contact sheet read: textured, doorway/exit
  visible, automap coherent.
- UD01 Cold Open walk: levelComplete tic 1925, HP 57, kills 18/18,
  replay match=true. Eyes: geometry/automap coherent; checkerboard =
  PWAD-alone missing IWAD textures (expected standalone), Glenn
  playtest still owed (pistol-start skill 4, secret, hub, ambush,
  finale, director heavy arrival).
- Op1 E1M1 walk (vault OP1.WAD, aggregate only): replay match=true,
  tic 2922 HP 34, script does not complete level. Eyes checkerboard
  standalone PWAD; **Op1 multi-WAD pack runtime is not wired** — the
  demo APK bakes one `demo.wad`. That, not D5, is the playable gap
  after first Android compile.

## Android readiness audit + VM fixes applied
No SDK on VM: **Android compile/APK/device UNTESTED, not claimed.**
Fixed before laptop leg: Gradle repositories (google/mavenCentral/
plugin portal, FAIL_ON_PROJECT_REPOS), `android.useAndroidX=true`,
engine `jvmTarget=17` (toolchain 21; use JDK 21 on laptop),
compile/targetSdk 35 to match AGP 8.7.3 (bump AGP+SDK together
later), explicit Compose foundation/ui/runtime + coroutines deps,
flavor declaration before sourceSets, verifyPersonalPack also gates
bundle/install/package, manifest roundIcon/allowBackup=false/wider
configChanges, bake script preflight/quoting/portable size+hash/
cleanup/repo-root. Remaining known: template swap is manual
(restore after), SAF code compiled as dead branch in personal APK
(runtime no-BYO satisfied), main-thread pack load may splash-delay
on BLU, release unsigned (debug sideload first), no androidTest/CI.

## Exact laptop commands (WSL2 Ubuntu, JDK 21, Linux SDK in WSL)
```bash
export ANDROID_HOME=$HOME/Android/Sdk
export PATH=$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
sdkmanager --licenses
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
cd ~/sovereign-nodes-engine   # WSL clone, not /mnt/c
git fetch origin feat/phase01-m0-kotlin-doom-scaffold
git checkout feat/phase01-m0-kotlin-doom-scaffold
git pull --ff-only
java -version                 # must be 21
./gradlew --version           # Gradle 8.14.3
# Bake + JVM test BEFORE template swap (Freedoom first):
bash scripts/bake-demo-pack.sh "$HOME/path/to/freedoom1.wad"
./gradlew test
cp app-android/android/build.gradle.kts.template app-android/build.gradle.kts
./gradlew :app-android:assemblePersonalDebug --stacktrace
ls -lh app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
sha256sum app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
unzip -l app-android/build/outputs/apk/personal/debug/app-personal-debug.apk | grep '\.so' || echo "no native libs"
adb devices
adb install -r app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
adb shell am start -n dev.sovereign.ultradoom/dev.sovereign.nodesengine.app.MainActivity
git checkout -- app-android/build.gradle.kts
git status --short            # baked assets git-ignored; expect clean
```
Official-WAD bake = same bake command with Glenn's WAD, rebuild,
personal only, never commit/share APK or pack. Release (unsigned,
do not install until signing decided):
`./gradlew :app-android:assemblePersonalRelease` +
`$ANDROID_HOME/build-tools/35.0.0/zipalign -c -P 16 -v 4 <apk>`.

## BLU B160V + Moto G 5G (2025) checklist (record each)
Fresh install splash->title <3s no picker; menus touch; NEW skill->
E1M1 exit; fullscreen (no debug column), compact overlay, RETRO
auto on BLU + override, frame governor ms/frame each display mode,
35 tics/s sustained; touch pads/gamepad/keyboard; audio focus;
15s attract + tap exit; SAVE->kill->LOAD exact; settings persist;
pause/home no sim jump; rotation/config keeps state; QUIT exits;
airplane mode; doorway visibility; APK size/SHA-256. Failures are
bugs, not waivers. Record QA D15 `docs/qa/runs/<date>_<sha>.json`.

Rollback: revert this package commit (config/docs only, no playsim).
