# UltraDooM / Sovereign Nodes Engine — Status, Decisions, Gaps, Next Steps

Date: 2026-12-18. Suitable for repo `docs/` (suggested: `docs/phase01/STATUS-2026-12-18.md`).
No main-branch edit made by this lane; PR placement is a separate, gated step.

## 1. Headline state (verified against workspace reports + local clone)

| Item | State | Evidence |
|---|---|---|
| PR | **#11 draft, unmerged**, branch `feat/phase01-m0-kotlin-doom-scaffold`, head **`18e2f4e`** | local clone `git log` head = `18e2f4e device-proof: park D5 10823…`; parent `2034729` (R46 docs) |
| CI | **None** — merge blocked under standing green-CI rule; no-CI exception not granted for #11 | memory/doom-engine; device package "no androidTest/CI" |
| D5 FULL | **10823** parked (Glenn 18 Dec 16:32 CST "You choose best, keep going" → park + device pivot) | `device-proof-2026-12-18/reports/DEVICE-PROOF-PACKAGE.md`, QA JSON `d5_full:10823` |
| D5 per-demo deaths | 824 / 253 / 2730 / 626 / 989 / 4409 / 482 / 510 = 10823 | lk-sg+el-top46 integration record (PR #11 `44744bc`, rollback = revert `44744bc`) |
| Corpus | **0/8 — demo-sync NOT claimed** | QA JSON `corpus:"0/8", demo_sync_claimed:false`; every R41–46 report |
| JVM suite | **209/209** (200 core/vanilla/ext + 9 tools-wad) | device package; `logs/suite-summary.txt` tools-wad 9/9 |
| Production compile | PASS, 44 sources, manual kotlinc, JDK 21 (VM) | device package |
| E1M1 anchor | tic 1244, HP 100, kills 5/17, levelComplete, hash `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`, replay match | `logs/anchor.log` end+replay lines |
| UD01 "Cold Open" | levelComplete tic 1925, HP 57, kills 18/18, replay match; checkerboard = PWAD-alone missing IWAD textures (expected standalone) | `logs/ud01.log` |
| Op1 E1M1 walk | replay match, tic 2922, HP 34, script does **not** complete; checkerboard standalone | `logs/op1.log` |
| Android compile/APK/device | **UNTESTED — no SDK on VM, not claimed** | QA JSON `android_compile:"untested-no-sdk-vm", device:"untested", status:"pass-vm-leg"` |
| Device package Drive | private unzipped `1_24FfDoIBVyFqIbOGbjyxOTxHPWlOdpg`, 19 files listed, `shared=false`, `md5_mismatch:[]` | `device-proof-2026-12-18/drive-uploads.json` |
| Payload hygiene | No WAD/music/pack in git or Drive package | device package README + report |

Milestones M0–M12 are built on PR #11 (14 Dec). Master plan is draft PR #13
(head `004e868b` per memory; verify live before citing). App previously
loaded on BLU B160V (slow/choppy, debug column; fullscreen/RETRO fix
`539c7af`) — laptop rebuild + retest still owed, so that is **not** current
device proof for `18e2f4e`.

## 2. Locked decisions (do not re-litigate in docs)

- **Route B clean-room** reimplementation. Do NOT read/copy linuxdoom,
  Chocolate, Mocha, Managed Doom, or GZDoom source; behavior from
  documentation/black-box only, per-module source log.
- **Full classic line**: Doom I, Ultimate Doom (E1–E4), Doom II
  (MAP01–32, full roster incl. Arch-vile/Icon of Sin, super shotgun),
  Final Doom TNT/Plutonia; Freedoom P1+P2 as test IWADs; all difficulties,
  vanilla PWADs, demos. Doom 64 = separate wishlist project; Doom 3 out.
- **Naming locked 14 Dec**: **UltraDooM** = unified campaign mode,
  **MegaDooM** = WAD-loader/megawad mode; engine = Sovereign Nodes Engine.
- **BYO knocked OUT (Glenn, 15 Dec)**: personal private build (Glenn +
  brother), campaign/music baked in at build time, straight to menu,
  **no BYO/import-wizard/SAF gate ever** in personal flavor. Commercial
  WAD/music never in git/public APK; bake is laptop/private only.
  Two flavors: UltraDooM first (prove engine), then Sovereign Nodes game.
- **Director KEPT** (Glenn, 16 Dec) in engine-core; UltraDooM waves/arsenal
  now, Nodes genealogy later.
- **D5 strict demo-sync corpus before v1.0** (Glenn, 14 Dec) — corpus
  acquisition is therefore binding, not optional polish.
- Survivor pairing KEPT (16 Dec): half-step division shr remainder-to-second
  × blockmap cols-descending. Later integrations on top: d3far256+jhnonproj
  (9845), el-gt256 (10091), el-top44 (10158), lk-sg+el-top46 stack (10823).
  Each is one-revert reversible (see §4).
- Operations design: 30 Operations / 196 maps once, maximal physical stitch,
  Master Levels secret/nested, community-WAD green-blue teleporter secrets,
  ID24-native HD/FHD default, death restarts Operation + corpse drop,
  Hodges PSX music normal deck with classic punching in on hard waves.
- QA D15: one JSON per run at `docs/qa/runs/<date>_<sha>.json`,
  status pass | fail | flaky | quarantined.

## 3. D5 summary — why parked at 10823

Progression: 6977 (pairing baseline) → 9845 → 10091 → 10158 → **10823**.
Rounds 41–46: **130 forms, five lever families falsified, zero strict
survivors, nothing integrated** (lk/el queue/exec timing, pain/threshold,
wake/sound/reaction, movement/cadence/projectile). Best rejected candidates
were census-rejected as survival/post-death artifacts (e.g. R41 lkstepproj
11062 with real E1M6 regression; R45 lookminus1-alerted 12413 death-regression
artifact; alertwake-los 10836 WAKE-blocked). Conclusion recorded in R43–46
reports: lk/el family exhausted at 10823; **corpus + device proof are the
binding constraints**, not another lever sweep. Do not retest falsified
families alone on this baseline; bracket signs are baseline-relative and
must be retested after any kept pairing.

## 4. Gaps / honest limits

1. **Corpus 0/8** — no demo-sync claim until the 8-demo corpus is acquired
   and passes. This is the v1.0 gate.
2. **Android compile/APK/device untested** for `18e2f4e` (no SDK on VM).
   Pre-laptop blockers fixed in `18e2f4e`: Gradle repos
   (google/mavenCentral/plugin portal, FAIL_ON_PROJECT_REPOS),
   `android.useAndroidX=true`, `jvmTarget=17` (toolchain 21; JDK 21 laptop),
   compile/targetSdk 35 + AGP 8.7.3 (bump together later), explicit Compose
   foundation/ui/runtime + coroutines deps, flavor-before-sourceSets,
   `verifyPersonalPack` also gates bundle/install/package, manifest
   roundIcon/`allowBackup=false`/wider configChanges, bake-script hardening.
3. **Op1 multi-WAD pack runtime NOT wired** — demo APK bakes one `demo.wad`.
   This, not D5, is the playable gap after first Android compile.
4. Known remaining Android issues: template swap is manual (restore after);
   SAF code compiled as dead branch in personal APK (runtime no-BYO
   satisfied); main-thread pack load may splash-delay on BLU; release
   unsigned (debug sideload first); no androidTest/CI.
5. **Glenn playtest owed**: UD01 pistol-start skill 4, secret, hub, ambush,
   finale, director heavy arrival.
6. **License undecided** (MPL-2.0 recommended in Lane B research, not legal
   advice, nothing applied); repo has no license, no CI. Splash/icon
   ©2026 Toxic Creationz placeholder — Glenn to confirm holder.
7. Asset teardown in-engine JDK leg owed; GPT Astra Android master plan
   incoming via Drive (filename owed by Glenn) — reconcile vs PR #11, do not
   duplicate.

## 5. Next laptop steps (exact, from device package)

Environment: WSL2 Ubuntu, JDK 21, Linux SDK in WSL (clone in WSL, not /mnt/c).

```bash
export ANDROID_HOME=$HOME/Android/Sdk
export PATH=$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
sdkmanager --licenses
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
cd ~/sovereign-nodes-engine
git fetch origin feat/phase01-m0-kotlin-doom-scaffold
git checkout feat/phase01-m0-kotlin-doom-scaffold
git pull --ff-only   # expect head 18e2f4e or later; record actual SHA
java -version        # must be 21
./gradlew --version  # Gradle 8.14.3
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
git status --short   # baked assets git-ignored; expect clean
```

Then, in order:
1. **BLU B160V + Moto G 5G (2025) acceptance** (record each): fresh-install
   splash→title <3s no picker; menus touch; NEW skill→E1M1 exit; fullscreen
   (no debug column), compact overlay, RETRO auto on BLU + override, frame
   governor ms/frame per display mode, 35 tics/s sustained; touch
   pads/gamepad/keyboard; audio focus; 15s attract + tap exit;
   SAVE→kill→LOAD exact; settings persist; pause/home no sim jump;
   rotation/config keeps state; QUIT exits; airplane mode; doorway
   visibility; APK size/SHA-256. Failures are bugs, not waivers.
   Record QA D15 `docs/qa/runs/<date>_<sha>.json`.
2. **Official-WAD bake** = same bake command with Glenn's WAD, rebuild,
   personal only; never commit/share APK or pack. Release is unsigned —
   do not install until signing decided
   (`assemblePersonalRelease` + `zipalign -c -P 16 -v 4 <apk>` check only).
3. **Wire Op1 multi-WAD pack runtime** (the playable gap).
4. **Corpus acquisition** for D5 0/8 → demo-sync gate.
5. Glenn calls: license, CI, signing, splash holder, Astra plan filename.

Rollback: device-proof commit `18e2f4e` is config/docs only (no playsim) —
revert it to roll back. D5 stack rollback: revert `44744bc` (→10158).

## 6. Verification notes for this consolidation

- Cross-checked: `device-proof-2026-12-18/` README, DEVICE-PROOF-PACKAGE.md,
  QA JSON, anchor/ud01/op1 logs, drive-uploads.json; `~/memory/topics/doom-engine.md`
  (decisions, R41–46, integrations); local clone head `18e2f4e`.
- Discrepancy handled: device package says "Base: PR #11 `20347297`" — that
  is the pre-package base; the package commit itself is `18e2f4e`. Both cited
  with roles, not conflated.
- Not verified live by this lane: GitHub PR state/mergeability, PR #13 head,
  Drive contents beyond the recorded upload manifest. Verify live before
  acting on those.
