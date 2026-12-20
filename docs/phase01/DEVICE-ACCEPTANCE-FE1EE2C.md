# Device acceptance package — PR #11 `fe1ee2c` (Round 11 refresh)

> **Superseded (R21):** run `DEVICE-ACCEPTANCE-708B6D2.md`
> (head `708b6d2`, suite 667/667, seam clusters + latch fix).
> This file is history; its "seam not wired" note is stale.

Supersedes for device purposes: `DEVICE-PROOF-PACKAGE.md`
(base `20347297`, suite 209/209) and `DEVICE-PACKAGE-R2.md`
(base `31b1fb9`, suite 263/263). Keep both as history; run **this**
one. Personal baked build only: **no BYO/picker/SAF at runtime, no
WAD/music/pack/APK bytes in git or Drive, never share the baked APK.**

## State this package accepts against

- PR #11 head **`fe1ee2c`** `fix(android): coldstart pack/DataStore
  off main thread (Round 10)`, JVM suite **614/614**, CI **4/4**
  (as reported to Round 11; re-verify on the PR before baking —
  if head moved, record the new head and re-check this doc's
  cold-start items still describe it).
- Anchor Freedoom1 E1M1: tic 1244, HP 100, kills 5/17,
  `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`,
  replay `match=true`. Corpus **0/8, demo-sync NOT claimed**.
  D5 FULL 10823 parked. **Device UNTESTED** — nothing below is
  claimed until a human runs it and records it.
- What changed since R2 that this package must prove on hardware:
  1. **Cold start off main thread (R10, `fe1ee2c`):** pack asset
     reads + SHA-256 verify + install and DataStore settings load
     run on `Dispatchers.IO`; main thread immediately shows
     `ULTRADOOM / Loading baked pack...`; audio focus + sink start
     only after a successful boot; boot scope is cancelled in
     `onDestroy`. R2's known gap "pack load on main thread in
     onCreate (cold-start risk on BLU)" is the thing now fixed —
     on device it is a hypothesis until §A2 passes.
  2. **Op1 multi-WAD pack runtime is wired** (manifest v2,
     `scripts/bake-pack.sh`): IWAD + PWAD(s) merge, later lumps
     win. The old package's "Op1 multi-WAD pack runtime is not
     wired" is stale.
  3. **Q5 save isolation (SNSV v15):** Director state is stripped
     on encode and rejected on decode/restore into inert sims;
     v1–v14 saves still decode. Older builds reject v15 saves
     typed — **copy any existing saves off-device before testing**
     if rolling back matters.
  4. **Q32 Director carry/species:** carry wiring + Sovereign
     species wave-pool behaviour shipped; feel/verdict is a
     playtest item, not a unit-test item.
  5. **Masked midtexture single-draw** (no vertical tiling,
     lower-unpegged floor-anchored) — doorway/curtain check §A4.
- Still true from R2: template AGP 8.7.3 / compile+targetSdk **35**
  / minSdk 26 / Gradle 8.14.3 / JDK **21**; personal
  `applicationId dev.sovereign.ultradoom`, version `0.1.0-demo`;
  pure Kotlin, no `.so` expected (16 KB ELF vacuous, zipalign
  still checked); whole pack in memory ~2x peak; release unsigned
  until debug-key signed for sideload; SAF code is a dead branch
  in the personal APK (runtime no-BYO); no androidTest.
- **Seam honesty:** the virtual seam chamber
  (`VIRTUAL-SEAM-PROTOTYPE.md`) is headless-proven but **not wired
  into Android EngineHost/GameShell**. Do not expect a seam
  chamber in this APK and do not fail the build for its absence;
  the device transition check is the normal
  exit → intermission → next map (§A4).

**Order (Glenn, 18 Dec 2026, unchanged): Phase A BLU B160V smooth
(Freedoom1) → Phase B Op1 complete (BLU) → Phase C Moto G 5G
(2025) regression.** Do not start Op1 device work until Phase A
passes or its failure is recorded with tier/mode/ms.

## Phase 0 — laptop preflight (WSL2 Ubuntu, once)

```bash
export ANDROID_HOME=$HOME/Android/Sdk
export PATH=$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
sdkmanager --licenses
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
cd ~/sovereign-nodes-engine        # WSL clone, not /mnt/c
git status --short                 # if app-android/build.gradle.kts is
                                   # modified (leftover template swap):
git checkout -- app-android/build.gradle.kts
git fetch origin feat/phase01-m0-kotlin-doom-scaffold
git checkout feat/phase01-m0-kotlin-doom-scaffold
git pull --ff-only
git rev-parse --short HEAD         # expect fe1ee2c; if newer, record it
                                   # and stop if cold-start code changed
java -version                      # must be 21
./gradlew --version                # Gradle 8.14.3
adb devices -l                     # note BLU + Moto serials; always adb -s
```

SDK 35, not 36 (AGP 8.7.3 ceiling; bump AGP+SDK together later).
A target-35 APK runs fine on the Moto G's Android 16.

## Phase A — BLU B160V, Freedoom1 first

Bake **before** template swap: the bake runs `:tools-wad:run` on
the JVM placeholder build; after the swap Gradle configures the
Android module and needs the SDK for every task.

```bash
# A1. Bake Freedoom alone (shell+perf+cold-start, no Op1 variables):
bash scripts/bake-pack.sh "$HOME/path/to/freedoom1.wad" --pack ultradoom-freedoom
#     expect: walk match=true, "Baked ... wads=1", manifest v2 roles,
#     attractFinalHash starting 5eefbb22 for the E1M1 script
./gradlew test                     # record count; VM suite was 614/614
cp app-android/android/build.gradle.kts.template app-android/build.gradle.kts
./gradlew :app-android:assemblePersonalDebug --stacktrace
ls -lh app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
sha256sum app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
unzip -l app-android/build/outputs/apk/personal/debug/app-personal-debug.apk \
  | grep -E 'assets/|\.so'         # 00-iwad.wad+attract+manifest; no .so
```

```bash
# A2. BLU cold start — the fe1ee2c acceptance core. Three cold runs:
BLU=<blu-serial>
adb -s $BLU install -r app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
adb -s $BLU shell pm clear dev.sovereign.ultradoom   # run 1 = fresh data
for i in 1 2 3; do
  adb -s $BLU shell am force-stop dev.sovereign.ultradoom
  adb -s $BLU logcat -c
  adb -s $BLU shell am start -W -n dev.sovereign.ultradoom/dev.sovereign.nodesengine.app.MainActivity
  sleep 5
  adb -s $BLU logcat -d | grep -iE 'ANR|Input dispatching timed out|FATAL|AndroidRuntime' || echo "no ANR/fatal in logcat"
done
bash scripts/device-acceptance.sh $BLU ~/device-records/blu-freedoom-debug
```

Record each (failures are bugs, not waivers):

- [ ] **Loading screen first:** `Loading baked pack...` appears
      immediately on cold start (before title), screen stays
      responsive — no frozen black frame, **no ANR dialog**
      ("isn't responding"), no picker/BYO ever. Time
      tap → loading → title by stopwatch (target title <3 s;
      `am start -W` TotalTime is process start, not title).
      All 3 runs recorded individually, worst run is the verdict.
- [ ] **Interrupt during loading:** cold start, immediately press
      Back / Home / rotate while `Loading baked pack...` shows.
      No crash, no stuck loading screen on return, no duplicate
      audio, title or clean exit — record which. (Boot scope is
      cancelled on destroy; a destroyed activity must not install
      content or start audio behind the launcher.)
- [ ] **Settings survive the async load:** change music/SFX
      volume, display mode, skill, touch opacity in SETTINGS;
      force-stop; cold start; values are the changed ones at
      first title interaction (DataStore now loads on IO during
      boot — a reset-to-default or late pop-in is a bug).
- [ ] Tier/mode readout `tier=LOW_END mode=RETRO` on fresh
      install. If STANDARD: record it — classify gap, do not
      hand-wave; check governor still sheds to RETRO within ~1 s
      of gameplay. Record BLU `memoryClass`/cores from the
      `device-acceptance.sh` record if readout surprises.
- [ ] Fullscreen: game owns panel, no reserved button column,
      only compact translucent touch overlay.

### A3. Release perf — judge "smooth" here, not on debug

Debug ART is far slower; a choppy debug build proves little.
Release is unsigned as built; debug-key sign for sideload only:

```bash
./gradlew :app-android:assemblePersonalRelease --stacktrace
bash scripts/sign-personal-release.sh \
  app-android/build/outputs/apk/personal/release/app-personal-release-unsigned.apk
# -> ...-signed.apk; zipalign -P 16 verified inside the script
adb -s $BLU install -r app-android/build/outputs/apk/personal/release/app-personal-release-signed.apk
# INSTALL_FAILED_UPDATE_INCOMPATIBLE (different cert): record it;
# uninstall loses saves — Glenn's call before uninstalling.
bash scripts/device-acceptance.sh $BLU ~/device-records/blu-freedoom-release
```

- [ ] Repeat A2 cold-start ×3 on signed release; record debug vs
      release tap→title side by side. **Phase A cold pass =
      loading screen immediate, no ANR in 3/3 runs, title <3 s
      on release.**

### A4. Gameplay checklist (release build, BLU)

- [ ] NEW GAME skill→E1M1; 5 min incl. zigzag fight; 35 tics/s
      sustained, no catch-up spiral, no governor cascade (mode
      must not stair-step to floor in <1 s steps), input-lag
      feel. Record mode + perceived fps per display mode tried
      (RETRO/HD640/HD960/NATIVE via SETTINGS; on LOW_END an
      in-session override works but restart returns to RETRO by
      design — verify and record).
- [ ] **Doorway/midtexture:** E1M1 doorway + exit visible and
      readable at RETRO; masked midtextures (grates/curtains)
      draw once — no vertical tiling/repeat stripes, floor-
      anchored where lower-unpegged; no checkerboard anywhere
      in Freedoom E1M1.
- [ ] Menus by touch only; 15 s idle attract plays (recorded
      E1M1, kills on the way), any tap exits to title; DEMO menu
      item same.
- [ ] **Save/load (Q5):** mid-E1M1 after taking damage and
      picking up a weapon: SAVE slot → force-stop → cold start →
      LOAD = exact position/HP/weapons/ammo. Quicksave + all 3
      slots labelled (map/skill/empty/corrupt) correctly; SAVE
      with no game running = toast, not crash. If a pre-v15 save
      exists on device, it still loads (v1–v14 decode); record
      save-format version if shown anywhere.
- [ ] **Audio:** music + SFX audible, volumes follow SETTINGS
      live; pause menu / title / intermission freeze music
      (Deck A not audible outside play); phone-call/notification
      audio-focus loss ducks or pauses and gain restores without
      crackle, doubling, or silence-forever; no crackling/
      starvation during the zigzag fight at RETRO.
- [ ] Pause/Home mid-fight → return: no sim jump (enemies/HP
      unchanged), no audio restart glitch. Rotation/config
      change keeps state. Airplane mode full run. QUIT exits to
      launcher; relaunch cold-starts clean.
- [ ] E1M1 exit → intermission → E1M2 entered with carryover
      (health/weapons as rules dictate); **no seam chamber is
      expected** (not wired on Android — see honesty note).
- [ ] **Q32 feel (record, Glenn verdict):** Director arrivals
      feel brutal-but-fair, not cheap; any Sovereign-species
      wave-pool appearances noted (map, moment); carry stacking
      across the E1M1→E1M2 boundary noted (what carried, did it
      feel earned or runaway). Synthetic-archetype tuning is
      unproven on real maps until this is played.

**Phase A pass = BLU release at RETRO (auto or governor-settled),
35 tics sustained, no spiral, cold title <3 s with loading screen
and zero ANR, save/load exact.** If still choppy at RETRO floor
on release: stop, record tier/mode/ms evidence; next levers are
`holder.setFixedSize` HWC upscale and audio/sim profiling —
cold-start off-main is done, do not re-litigate it without A2
evidence. Not Op1.

## Phase B — Op1 complete (BLU, only after Phase A)

```bash
# B1. IWAD + Op1 PWAD (load order, later lumps win). Freedoom IWAD
# first; official IWAD = same command with Glenn's file, personal
# only, never commit/share APK or pack.
bash scripts/bake-pack.sh "$HOME/path/to/freedoom1.wad" "$HOME/path/to/OP1.WAD" \
  --pack ultradoom-op1 --map E1M1
#     expect wads=2; attract recorded against MERGED pack, match=true.
#     --skill/--seed are NEW GAME manifest values; attract skill
#     comes from the script (skill 2), attract seed fixed 42.
./gradlew :app-android:assemblePersonalRelease --stacktrace
bash scripts/sign-personal-release.sh \
  app-android/build/outputs/apk/personal/release/app-personal-release-unsigned.apk
sha256sum app-android/build/outputs/apk/personal/release/app-personal-release-signed.apk
adb -s $BLU install -r app-android/build/outputs/apk/personal/release/app-personal-release-signed.apk
adb -s $BLU shell pm clear dev.sovereign.ultradoom
bash scripts/device-acceptance.sh $BLU ~/device-records/blu-op1-release
```

- [ ] Cold start ×3 again with the bigger pack: loading screen
      immediate, no ANR, title time vs Phase A recorded (bigger
      pack = longer IO load + ~2x memory; regression recorded,
      not eyeballed away). `dumpsys meminfo` in the record.
- [ ] No checkerboard: IWAD textures survive PWAD TEXTURE1,
      PWAD textures/flats/sprites override, sky present;
      attract replays the merged pack, tap exits.
- [ ] Op1 maps playable in order as baked, exits/intermissions
      work, doorway/midtexture check repeated on a PWAD map,
      SAVE→kill→LOAD exact on a PWAD map (Q5 on merged pack),
      music/SFX from merged pack, DEHACKED/ID24 effects present
      if the pack carries them.
- [ ] Smoothness re-check on BLU with Op1: tier/mode, 35 tics,
      governor behaviour vs Phase A numbers.
- [ ] Q32 on Op1 maps: Director arrivals / species pool / carry
      feel recorded per map played — this is the real-map tuning
      evidence Q32 is waiting on.
- [ ] Negative gate (laptop, once): rename one baked asset →
      `assemblePersonalRelease` fails in `verifyPersonalPack`
      naming it; restore → passes. Missing/corrupt pack on
      device = red fatal screen, **no audio focus held, never a
      picker** (only if Glenn approves a deliberate bad bake;
      restore the good APK after).

## Phase C — Moto G 5G (2025) regression

Same signed-release APK files as A3/B (record SHA-256 once,
install that exact file — do not rebuild between devices):

```bash
MOTO=<moto-serial>
adb -s $MOTO install -r app-android/build/outputs/apk/personal/release/app-personal-release-signed.apk
bash scripts/device-acceptance.sh $MOTO ~/device-records/moto-op1-release
```

- [ ] Cold start ×3: loading screen, no ANR, title time (expect
      faster than BLU; record, don't assume).
- [ ] A4 checklist abbreviated + display modes HD640/HD960/
      NATIVE frame feel (STANDARD tier, 16 ms cap), settings
      persist across cold start, save/load exact, audio focus,
      gamepad/keyboard if available.
- [ ] Freedoom APK (Phase A file) also installed once on Moto if
      time permits; Op1 file is the required one. Moto is
      regression, not the perf gate — BLU numbers decide smooth.

## Close-out

```bash
git checkout -- app-android/build.gradle.kts   # restore JVM placeholder
git status --short   # baked assets git-ignored; expect clean.
                     # Any .wad/.sntc/.apk showing here = STOP,
                     # do not commit, report it.
```

Record QA D15 one JSON per run: `docs/qa/runs/<date>_<sha>.json`
(template: `docs/qa/device-acceptance-template.json`) with head
SHA, APK SHA-256/size per phase, pack name, device
serials/models, tier/mode, 3 cold times per phase, ANR count,
debug-vs-release verdict, Op1 result, Q5/Q32 notes. Attach the
`device-acceptance.sh` record dirs' text output. Failures are
filed as bugs with the record attached, not waived.

Rollback: revert this docs/script/template patch (no playsim, no
save-format change). Device rollback: reinstall previous APK;
note v15 saves will not load in pre-v15 builds (typed reject) —
that is Q5 working, not data loss, if copies were kept.

## Explicitly untested until this package is run

Android compile on the laptop at `fe1ee2c`; APK install on either
device; loading-screen/ANR behaviour of the R10 cold-start fix;
DataStore async settings load; BLU tier classification values;
governor/RETRO smoothness; Op1 merged-pack play on hardware;
Q5 save/load on hardware (incl. pre-v15 save decode); Q32 feel;
audio focus/deck behaviour on hardware; doorway/midtexture at
RETRO on a real panel; release signing script end-to-end.
