# Lane 07 — Android device package refresh R2 (BLU smooth first, then Op1)

Base: PR #11 `31b1fb9`, suite 263/263 (integrator record), anchor
`5eefbb22`. Repo read-only, untouched (verified clean after
`git apply --check`). No Drive/git push, no BYO/payload (0
`.wad/.apk/.sntc` in lane), no execution-risk flag tripped.
Codex Brain routed first: `~/brain.md` → INDEX Android/Kotlin/game
nodes (16 KB, ADB dual-device, Gradle/manifest, frame-budget,
perf-diagnostics/LMK, bake zones, Op1 pack proof, demo-APK Tier 1,
renderer-gaps/RETRO). Applied: `adb -s <serial>`, never judge smooth
on debuggable APK, 16 KB zipalign check, fail-closed baked pack,
RETRO not stripped content.

## Order (Glenn priority)

**Phase A BLU B160V smooth → Phase B Op1 complete → Phase C Moto G
regression.** Full exact-command checklist:
`files/docs/phase01/DEVICE-PACKAGE-R2.md` (patch adds it as
`docs/phase01/DEVICE-PACKAGE-R2.md`). Gate: Op1 device work does not
start until BLU release build passes (RETRO auto/governor-settled,
35 tics sustained, cold <3 s title) or failure is recorded with
tier/mode evidence.

## What was stale / broken at 31b1fb9 (verified by code read)

1. `ANDROID-LAPTOP-LEG.md`: SDK 36 (template pins 35/AGP 8.7.3),
   template-swap before bake (bake then needs SDK to configure),
   public/SAF-first flow, no Op1/perf. `DEVICE-PROOF-PACKAGE.md`:
   base `20347297`, suite 209, "Op1 not wired" — closed in code.
2. Personal `DemoScreen` had **no tier/mode readout** (DEBUG panel is
   public-flavor only) — BLU RETRO proof was blind.
3. Release APK unsigned, no signing path — R8 perf build could not
   be installed at all; debug-only perf judgment would mislead.
4. No `noCompress` for `.wad/.sntc` — inflate on main-thread pack
   load (lane09 proposal E16, still open).
5. `bake-demo-pack.sh` did not clear stale bake files (Op1 leftovers
   → verifyPersonalPack rejects, confusingly).
6. `bake-pack.sh`: `--skill/--seed` silently manifest-only (attract
   skill from script, seed fixed 42), `+` in WAD path breaks joined
   walk arg, no java preflight.
7. Carried gaps (documented, not patched blind): main-thread pack
   load+SHA+parse before first frame; ~2x pack memory; software
   lockCanvas upscale, no `setFixedSize`; SAF dead branch in
   personal APK; README+template JSON ride in APK assets; LOW_END
   display override does not persist across restart (by design);
   BLU memoryClass/cores/isLowRam UNVERIFIED; no androidTest/CI.

Round-1 perf + Op1 verified present in code: true-RETRO
`widescreen=false`, governor shed order + EMA reset + work-ms
excluding lockCanvas wait, STANDARD cap 16 ms, `isLowRamDevice`,
manifest-v2 PackLoader/merge fixes, `verifyPersonalPack` hash/stale
gate on assemble/bundle/install/package.

## Patch (lane only, applies clean to 31b1fb9)

`lane07-android-r2.patch` — 8 files: new DEVICE-PACKAGE-R2.md;
superseded/stale banners on the two old docs; template
`androidResources.noCompress += wad,sntc` (fallback noted in-file);
DemoScreen tier/mode overlay readout; `scripts/sign-personal-release.sh`
(zipalign -P 16 → apksigner debug key → verify; sideload only);
bake-demo stale-clear; bake-pack skill/seed/java/`+` guards.
Changed files also under `files/` mirroring repo paths.
Rollback: revert patch (docs/scripts/template/readout, no playsim).

## Verified / assumed / untested

- **Verified:** base HEAD/suite record; code-read findings above;
  `bash -n` all 3 scripts; guard exits (skill 9, `+` path, missing
  APK) exit 1 with named errors; `git apply --check` OK against
  repo at `31b1fb9`, repo status clean after; lane payload scan 0.
- **Assumed:** BLU classifies LOW_END; laptop WSL2 JDK 21 + SDK 35;
  Freedoom1/OP1 files on laptop; debug keystore exists after a
  debug build/install.
- **Untested (no SDK on VM, claim none):** Android compile (incl.
  `androidResources.noCompress` DSL + DemoScreen readout), APK,
  bake end-to-end, signing script against a real APK, all device
  items. Exact laptop sequence is in DEVICE-PACKAGE-R2.md Phase
  0/A/B/C; first compile errors, if any, are data — record verbatim.

## Exact commands (headline; full checklist in R2 doc)

```bash
export ANDROID_HOME=$HOME/Android/Sdk
export PATH=$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
cd ~/sovereign-nodes-engine && git checkout feat/phase01-m0-kotlin-doom-scaffold && git pull --ff-only
# Phase A BLU smooth:
bash scripts/bake-pack.sh "$HOME/path/to/freedoom1.wad" --pack ultradoom-freedoom
./gradlew test
cp app-android/android/build.gradle.kts.template app-android/build.gradle.kts
./gradlew :app-android:assemblePersonalDebug --stacktrace
adb -s <blu-serial> install -r app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
adb -s <blu-serial> shell pm clear dev.sovereign.ultradoom
adb -s <blu-serial> shell am start -W -n dev.sovereign.ultradoom/dev.sovereign.nodesengine.app.MainActivity
./gradlew :app-android:assemblePersonalRelease --stacktrace
bash scripts/sign-personal-release.sh app-android/build/outputs/apk/personal/release/app-personal-release-unsigned.apk
adb -s <blu-serial> install -r app-android/build/outputs/apk/personal/release/app-personal-release-signed.apk
# Phase B Op1 (only after A passes):
bash scripts/bake-pack.sh "$HOME/path/to/freedoom1.wad" "$HOME/path/to/OP1.WAD" --pack ultradoom-op1 --map E1M1
./gradlew :app-android:assemblePersonalDebug --stacktrace
# Close-out:
git checkout -- app-android/build.gradle.kts && git status --short
```
