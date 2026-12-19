# Device package R2 — BLU smooth first, then Op1 complete

Base: PR #11 `31b1fb9` (swarm-all integration), JVM suite **263/263**,
anchor `5eefbb22` unchanged, D5 parked FULL 10823, corpus 0/8,
demo-sync NOT claimed. Personal baked build only: **no BYO/picker/SAF
in personal flavor**, no WAD/music/pack/APK bytes in git or Drive.

**Order (Glenn, 18 Dec 2026): Phase A BLU B160V smooth → Phase B Op1
complete → Phase C Moto G regression.** Do not start Op1 device work
until Phase A passes or its failure is recorded with tier/mode/ms.
Op1 on a choppy BLU proves nothing about either.

## Verified / assumed / untested

- **Verified (VM, code read at `31b1fb9`):** Op1 manifest-v2 pack
  runtime + `scripts/bake-pack.sh` integrated (lane01); Android perf
  fixes integrated (lane09: true-RETRO 320x200 `widescreen=false`,
  governor sheds interpolation→widescreen→resolution→integerScale,
  EMA reset after downgrade, governor judges work-ms excluding
  `lockCanvas` wait, STANDARD cap 16 ms, `isLowRamDevice`⇒LOW_END,
  public flavor applies `DeviceProfile`); `verifyPersonalPack` gates
  personal assemble/bundle/install/package, hash-exact + stale-file
  gate; template AGP 8.7.3 / Kotlin 2.2.10 / compile+targetSdk **35**
  / minSdk 26 / Gradle 8.14.3; personal `applicationId`
  `dev.sovereign.ultradoom`, version `0.1.0-demo`; no native libs in
  template (pure Kotlin, 16 KB ELF vacuous, zipalign still checked).
- **Assumed:** BLU B160V classifies LOW_END (memoryClass ≤128, or
  129–192 with ≤4 cores, or `isLowRamDevice`) — its actual values are
  UNVERIFIED until read on device; Freedoom1 IWAD on laptop; WSL2
  clone with JDK 21 + Linux Android SDK in WSL (not `/mnt/c`).
- **Untested (no SDK on VM — claim none):** Android compile, APK,
  install, every device item below, `bake-pack.sh` end-to-end via
  Gradle, release signing script. First laptop compile may surface
  template/Gradle issues; that is expected, record exact errors.

Known gaps carried in: pack load+SHA+parse on main thread in
`onCreate` before first frame (cold-start risk on BLU); whole pack
in memory ~2x peak; software `lockCanvas` upscale (no
`holder.setFixedSize` yet — laptop-leg decision after Phase A data);
personal `DemoScreen` tier/mode readout added in R2 patch (public
DEBUG panel does not exist in personal flavor); release APK unsigned
until signed (script below, debug key, sideload only); SAF code is a
dead branch in personal APK (runtime no-BYO satisfied); no
androidTest/CI; APK assets also contain `README.md` +
`pack-manifest.template.json` from the personal assets dir (harmless,
not payload — confirm in listing, do not mistake for pack files).

## Phase 0 — laptop preflight (WSL2 Ubuntu, once)

```bash
export ANDROID_HOME=$HOME/Android/Sdk
export PATH=$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
sdkmanager --licenses
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
cd ~/sovereign-nodes-engine        # WSL clone, not /mnt/c
git fetch origin feat/phase01-m0-kotlin-doom-scaffold
git checkout feat/phase01-m0-kotlin-doom-scaffold
git pull --ff-only
git rev-parse --short HEAD         # expect 31b1fb9 or R2 successor; record it
java -version                      # must be 21
./gradlew --version                # Gradle 8.14.3
adb devices -l                     # note BLU + Moto serials; always adb -s <serial>
```

SDK 35, not 36: template pins compile/targetSdk 35 for AGP 8.7.3
(bump AGP+SDK together later). A target-35 APK runs fine on the
Moto G's Android 16. Older docs saying SDK 36 are stale.

## Phase A — BLU smooth (Freedoom single-IWAD first)

Bake **before** template swap: bake runs `:tools-wad:run` on the JVM
placeholder build; after the swap Gradle configures the Android
module and needs the SDK for every task.

```bash
# A1. Bake Freedoom alone (proves shell+perf, no Op1 variables):
bash scripts/bake-pack.sh "$HOME/path/to/freedoom1.wad" --pack ultradoom-freedoom
#     expect: walk match=true, "Baked ... wads=1", manifest v2 roles
./gradlew test                     # record count; VM suite was 263/263
cp app-android/android/build.gradle.kts.template app-android/build.gradle.kts
./gradlew :app-android:assemblePersonalDebug --stacktrace
ls -lh app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
sha256sum app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
unzip -l app-android/build/outputs/apk/personal/debug/app-personal-debug.apk \
  | grep -E 'assets/|\.so'         # 00-iwad.wad+attract+manifest; expect no .so
```

```bash
# A2. BLU first. Clean cold start:
BLU=<blu-serial>
adb -s $BLU install -r app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
adb -s $BLU shell pm clear dev.sovereign.ultradoom
adb -s $BLU logcat -c
adb -s $BLU shell am start -W -n dev.sovereign.ultradoom/dev.sovereign.nodesengine.app.MainActivity
adb -s $BLU shell dumpsys meminfo dev.sovereign.ultradoom | head -n 30
adb -s $BLU logcat -d -v time *:E | tail -n 50
```

Record each (failures are bugs, not waivers):

- [ ] Cold: splash→title time (target <3 s; `am start -W` TotalTime
      is process start, not title — time title by eye/stopwatch too;
      main-thread pack load is the known risk), no picker/BYO ever.
- [ ] Tier/mode readout: `tier=LOW_END mode=RETRO` on fresh install.
      If STANDARD: record it — classify gap, do not hand-wave; check
      governor still sheds to RETRO within ~1 s of gameplay.
- [ ] Fullscreen: game owns panel, no reserved button column, only
      compact translucent touch overlay; doorway/exit visible.
- [ ] Smooth: NEW GAME skill→E1M1, 5 min play incl. zigzag fight;
      35 tics/s sustained, no catch-up spiral, no governor cascade
      (mode must not stair-step to floor in <1 s steps), input lag
      feel, audio not crackling/starved. Record mode + perceived fps
      per display mode tried (RETRO/HD640/HD960/NATIVE via SETTINGS;
      on LOW_END an in-session override works but restart returns to
      RETRO by design — verify and record).
- [ ] Menus by touch only; 15 s idle attract plays, tap exits;
      SAVE→kill app→LOAD exact position/HP; settings persist;
      pause/home no sim jump; rotation keeps state; audio focus
      loss/gain; airplane mode full run; QUIT exits to launcher.
- [ ] E1M1 exit→intermission→E1M2.

```bash
# A3. Release perf — never judge "smooth" on the debuggable APK alone
# (debug ART is far slower; Codex frame-budget node). Release is
# unsigned as built; sign with the debug key for sideload only:
./gradlew :app-android:assemblePersonalRelease --stacktrace
bash scripts/sign-personal-release.sh \
  app-android/build/outputs/apk/personal/release/app-personal-release-unsigned.apk
# -> ...-signed.apk next to it; zipalign -P 16 verified inside script
adb -s $BLU install -r app-android/build/outputs/apk/personal/release/app-personal-release-signed.apk
# If INSTALL_FAILED_UPDATE_INCOMPATIBLE (different cert): record it,
# uninstall loses saves — Glenn's call before uninstalling.
```

- [ ] Repeat A2 smooth items on signed release; record debug vs
      release cold time + mode + feel side by side. **Phase A pass =
      BLU release build at RETRO (auto or governor-settled), 35 tics
      sustained, no spiral, cold <3 s to title.** If still choppy at
      RETRO floor on release: stop, record tier/mode/ms evidence;
      next levers in order are `holder.setFixedSize` HWC upscale,
      off-main-thread pack load, audio/sim profiling — not Op1.

## Phase B — Op1 complete (only after Phase A)

```bash
# B1. Re-bake IWAD + Op1 PWAD (load order, later lumps win).
# Freedoom IWAD first; official IWAD = same command, Glenn's file,
# personal only, never commit/share APK or pack.
bash scripts/bake-pack.sh "$HOME/path/to/freedoom1.wad" "$HOME/path/to/OP1.WAD" \
  --pack ultradoom-op1 --map E1M1
#     expect wads=2; attract recorded against MERGED pack, match=true.
#     Note: --skill/--seed are NEW GAME manifest values; attract
#     skill comes from the script (skill 2), attract seed fixed 42.
./gradlew :app-android:assemblePersonalDebug --stacktrace
sha256sum app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
adb -s $BLU install -r app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
adb -s $BLU shell pm clear dev.sovereign.ultradoom
adb -s $BLU shell am start -W -n dev.sovereign.ultradoom/dev.sovereign.nodesengine.app.MainActivity
```

- [ ] No checkerboard: IWAD textures survive PWAD TEXTURE1 (the
      lane01 merge fix), PWAD textures/flats/sprites override, sky
      present; attract replays merged pack, tap exits.
- [ ] Op1 maps playable in order (E1M1→… as baked), exits/intermissions
      work, SAVE→kill→LOAD exact on a PWAD map, music/SFX from merged
      pack, DEHACKED/ID24 effects present if pack carries them.
- [ ] Smoothness re-check on BLU with Op1 pack (bigger pack = longer
      main-thread load + ~2x memory): cold time, tier/mode, 35 tics.
      Regression vs Phase A numbers recorded, not eyeballed away.
- [ ] Negative gate (laptop, once): rename one baked asset →
      `assemblePersonalDebug` fails in `verifyPersonalPack` naming
      it; restore → passes. Missing pack = fatal screen on device,
      never a picker (only if Glenn approves a deliberate bad bake).

## Phase C — Moto G 5G (2025) regression

Same signed-release APK as Phase A3/B (record SHA-256 once, install
that exact file): `adb -s <moto-serial> install -r <apk>`, then A2
checklist abbreviated + display modes HD640/HD960/NATIVE frame feel
(STANDARD tier, 16 ms cap), gamepad/keyboard if available. Moto is
regression, not the perf gate — BLU numbers decide smooth.

## Close-out

```bash
git checkout -- app-android/build.gradle.kts   # restore JVM placeholder
git status --short   # baked assets git-ignored; expect clean
```

Record QA D15 one JSON per run: `docs/qa/runs/<date>_<sha>.json`
with APK SHA-256/size, pack name, device serials/models, tier/mode,
cold times, debug-vs-release verdict, Op1 result. Rollback: revert
R2 patch (docs/scripts/template/readout only, no playsim).
