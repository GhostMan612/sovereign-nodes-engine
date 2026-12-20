# Device acceptance package — PR #11 `708b6d2` (Round 21 refresh)

Supersedes for device purposes: `DEVICE-ACCEPTANCE-FE1EE2C.md`
(head `fe1ee2c`, suite 614/614), `DEVICE-PACKAGE-R2.md` and
`DEVICE-PROOF-PACKAGE.md`. Keep all three as history; run **this**
one. Personal baked build only: **no BYO/picker/SAF at runtime, no
WAD/music/pack/APK bytes in git or Drive, never share the baked APK.**

## State this package accepts against

- PR #11 draft head **`708b6d2`** (R20 docs head; feat `fe64ecf`),
  JVM suite **667/667**, Python **111/111** (corpus-oracle 58 +
  QA 43 + scripts 10), CI 8/8 CLEAN as reported to Round 21 —
  re-verify on the PR before baking; if head moved, record the new
  head and re-check the seam/latch items below still describe it.
  Merge is Glenn's call; this package does not merge anything.
- Anchor Freedoom1 E1M1: tic 1244, HP 100, kills 5/17,
  `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`,
  replay match. Corpus **0/8, demo-sync NOT claimed**. D5 FULL
  10823 parked. **Device UNTESTED** — nothing below is claimed
  until a human runs it and records it. CI `android-compile` is
  compile evidence only.
- What changed since `fe1ee2c` that this package must prove:
  1. **Seam clusters wired (R17–R19):** at pack install the host
     prepares both campaign clusters independently fail-closed —
     opening `OP1-E1M1-E1M3` (E1M1+E1M2+E1M3) and rejoin
     `OP1-E1M4-E1M5` (E1M4+E1M5). Campaign entry at E1M1 or E1M4
     routes into the prepared cluster lump; anything else fails
     closed to single-map. E1M9 secret is a singleton: entered by
     secret exit, returns to E1M4, where the rejoin then routes.
     Each cluster is either `GRAFTED` (seam corridors walkable)
     or `HOST_DRIVEN_FALLBACK` (graft denied; host teleports at
     seam crossings, keys reset per origin). **Fallback is a
     valid outcome, not a failure** — but which mode each cluster
     got on the real pack, and why, is exactly what must be
     reported. Boot now prepares two clusters: cold-start cost
     includes both (boot cost ×2 vs the R11 package).
  2. **Latch fix (R20, `fe64ecf`):** `beginCluster` refusal is
     fail-closed at all three host call sites; an explicit
     re-start during intermission exits legacy single-step
     instead of being swallowed as `AlreadyAdvanced`. §B5 is the
     on-device spot-check; the JVM regression test is the proof
     of record, device is confirmation.
  3. **Q5 strict save (R7, SNSV v15)** and **Q32 Director
     carry/species (R8)** carry over from the R11 package —
     still unproven on hardware, re-checked in §A4/§B4.
  4. **Cold start off main thread (R10)** carries over — §A2,
     now with both-cluster preparation inside the boot cost.
- **Mode-reporting gap (known, R21 audit):** `EngineHost.status`
  carries the per-cluster mode (`... OP1-E1M1-E1M3 corridors
  grafted (N)` / `... seam host-driven fallback (graft denied)`,
  and `Playing <cluster> (seam corridors grafted|seam host-driven
  fallback)`), but at `708b6d2` no UI surface or log line renders
  `host.status` outside the fatal-pack screen (grep-verified
  R21). So on device: record any status text actually visible,
  and determine mode **behaviourally** (§B3: walkable corridor
  vs teleport + key reset). "Mode not visible anywhere" is a
  finding to report, not a pass and not a build failure.
- Still true from R11: AGP 8.7.3 / compile+targetSdk **35** /
  minSdk 26 / Gradle 8.14.3 / JDK **21**; personal
  `applicationId dev.sovereign.ultradoom`, version `0.1.0-demo`;
  pure Kotlin, no `.so` expected (zipalign still checked); whole
  pack in memory ~2x peak; release unsigned until debug-key
  signed for sideload; no androidTest. Python bake verifier
  duplicate-key last-wins follow-up still open (fail-closed:
  device stricter than bake).

**Order (Glenn, unchanged): laptop Freedoom bake → Phase A BLU
B160V (Freedoom) → Phase B official-WAD/Op1 bake on BLU →
Phase C Moto G 5G (2025) regression.** Do not start Phase B
device work until Phase A passes or its failure is recorded
with tier/mode/ms. Freedoom first proves shell/perf/cold-start
with no commercial-data variables; the official-WAD bake is the
same commands with Glenn's file, personal only.

## Phase 0 — laptop preflight (WSL2 Ubuntu, once)

```bash
export ANDROID_HOME=$HOME/Android/Sdk
export PATH=$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
sdkmanager --licenses
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
cd ~/sovereign-nodes-engine        # WSL clone, not /mnt/c
git status --short                 # leftover template swap? restore:
git checkout -- app-android/build.gradle.kts
git fetch origin feat/phase01-m0-kotlin-doom-scaffold
git checkout feat/phase01-m0-kotlin-doom-scaffold
git pull --ff-only
git rev-parse --short HEAD         # expect 708b6d2; if newer, record
                                   # it and re-check seam/latch items
java -version                      # must be 21
./gradlew --version                # Gradle 8.14.3
adb devices -l                     # note BLU + Moto serials; always adb -s
```

SDK 35, not 36 (AGP 8.7.3 ceiling; bump AGP+SDK together later).
A target-35 APK runs fine on the Moto G's Android 16.

## Phase A — BLU B160V, Freedoom bake first

Bake **before** template swap: the bake runs `:tools-wad:run` on
the JVM placeholder build; after the swap Gradle configures the
Android module and needs the SDK for every task.

```bash
# A1. Bake Freedoom alone:
bash scripts/bake-pack.sh "$HOME/path/to/freedoom1.wad" --pack ultradoom-freedoom
#     expect: walk match=true, "Baked ... wads=1", manifest v2 roles,
#     attractFinalHash starting 5eefbb22 for the E1M1 script
./gradlew test                     # record count; VM suite was 667/667
cp app-android/android/build.gradle.kts.template app-android/build.gradle.kts
./gradlew :app-android:assemblePersonalDebug --stacktrace
ls -lh app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
sha256sum app-android/build/outputs/apk/personal/debug/app-personal-debug.apk
unzip -l app-android/build/outputs/apk/personal/debug/app-personal-debug.apk \
  | grep -E 'assets/|\.so'         # 00-iwad.wad+attract+manifest; no .so
```

Note: Freedoom1 also has E1M1–E1M5, so both clusters prepare
against the Freedoom pack too — Phase A already exercises seam
routing (§B3 checks apply in Phase A with Freedoom maps; Phase B
repeats them on the official/Op1 pack, which is the verdict).

```bash
# A2. BLU cold start. Three cold runs (boot now prepares BOTH
# clusters; record whether title time regressed vs R11 package):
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
      immediately, screen responsive, **no ANR dialog**, no
      picker/BYO ever. Stopwatch tap → loading → title (target
      title <3 s on release; `am start -W` TotalTime is process
      start, not title). All 3 runs recorded; worst is verdict.
- [ ] **Interrupt during loading:** Back / Home / rotate while
      loading shows. No crash, no stuck loading, no duplicate
      audio on return — record which.
- [ ] **Settings survive async load:** change music/SFX volume,
      display mode, skill, touch opacity; force-stop; cold
      start; changed values present at first title interaction.
- [ ] Tier/mode readout `tier=LOW_END mode=RETRO` on fresh
      install (record actual; STANDARD = classify gap, check
      governor sheds to RETRO within ~1 s of gameplay).
- [ ] Fullscreen: game owns panel, compact translucent overlay.

### A3. Release perf — judge "smooth" here, not on debug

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

- [ ] Repeat A2 cold-start ×3 on signed release; debug vs
      release tap→title side by side. **Phase A cold pass =
      loading immediate, no ANR 3/3, title <3 s on release.**

### A4. Gameplay checklist (release, BLU)

- [ ] NEW GAME skill→E1M1; 5 min incl. zigzag fight; 35 tics/s
      sustained, no catch-up spiral, no governor cascade;
      record mode + perceived fps per display mode tried.
- [ ] **Doorway/midtexture:** masked midtextures draw once, no
      vertical tiling, no checkerboard in E1M1.
- [ ] Menus by touch; 15 s idle attract plays, tap exits; DEMO
      menu item same.
- [ ] **Save/load (Q5 strict):** mid-E1M1 after damage + weapon
      pickup: SAVE → force-stop → cold start → LOAD = exact
      position/HP/weapons/ammo. All 3 slots + quicksave labelled
      correctly; SAVE with no game = toast, not crash. Pre-v15
      save if one exists still loads. Strict-profile save must
      not resurrect Director state (no Director arrivals in a
      strict run after load — note profile used).
- [ ] **Audio:** music+SFX, volumes live; pause/title/
      intermission freeze music; audio-focus loss ducks/pauses,
      gain restores clean; no crackle in zigzag fight at RETRO.
- [ ] Pause/Home mid-fight → return: no sim jump; rotation
      keeps state; airplane-mode run; QUIT → launcher; relaunch
      cold-starts clean.
- [ ] **Q32 feel (Glenn verdict):** Director arrivals
      brutal-but-fair; Sovereign-species wave-pool appearances
      noted (map, moment); carry across map boundary noted.

**Phase A pass = BLU release RETRO, 35 tics sustained, cold
title <3 s, zero ANR, save/load exact, seam routing per §B3
(Freedoom maps).** If choppy at RETRO floor on release: stop,
record tier/mode/ms; do not proceed to Phase B on hope.

## Phase B — official-WAD / Op1 bake (BLU, only after Phase A)

```bash
# B1. Official IWAD + Op1 PWAD (load order, later lumps win).
# Personal only; never commit/share APK or pack. Freedoom-IWAD
# variant = same command with freedoom1.wad if Glenn wants the
# intermediate step recorded separately.
bash scripts/bake-pack.sh "$HOME/path/to/DOOM.WAD" "$HOME/path/to/OP1.WAD" \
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

- [ ] Cold start ×3 with bigger pack + both-cluster prepare:
      loading immediate, no ANR, title vs Phase A recorded.
- [ ] No checkerboard: IWAD textures survive PWAD TEXTURE1,
      PWAD overrides win, sky present; attract replays merged
      pack, tap exits.

### B3. Seam cluster checks (the R17–R20 verdict)

For **each** cluster record: mode determined behaviourally
(GRAFTED = walkable corridor between origins, keys/position
continuous; HOST_DRIVEN_FALLBACK = teleport at crossing, keys
reset on origin entry, `Seam checkpoint: <origin>` status if
visible), any status text actually visible verbatim, and any
denial reason if shown. Neither mode alone fails the phase;
**unreported mode, blocked play, or wrong-map landing fails.**

- [ ] **Opening E1M1–E1M3:** NEW GAME enters E1M1 inside the
      cluster (not single-map E1M1). Cross E1M1→E1M2 and
      E1M2→E1M3 boundaries: corridor walk or fallback teleport,
      no intermission at internal boundaries, carryover intact,
      automap sane. E1M3 normal exit → intermission → E1M4
      (rejoin routes, next check). Internal exits must not
      advance the campaign twice or skip a map.
- [ ] **E1M9 secret:** E1M3 secret exit → E1M9 single map plays;
      E1M9 exit returns to **E1M4** (not E1M1, not E1M5), and
      the rejoin cluster routes from there.
- [ ] **Rejoin E1M4+E1M5:** arriving at E1M4 (either path)
      enters the rejoin cluster; E1M4→E1M5 crossing as above;
      E1M5 exit → intermission → E1M6, carryover intact.
      Continuation must never be dragged back to E1M1.
- [ ] **Mid-cluster save/load:** SAVE inside opening cluster
      (E1M2 area) and inside rejoin (E1M5 area); force-stop;
      LOAD each = exact position/HP/weapons, cluster still
      bound (exit advances from final origin, not single-step
      from the save origin). Intermission save after a cluster
      exit loads unbound and advances normally.
- [ ] **Boot cost ×2:** cold title time with both clusters
      preparing vs Phase A number, recorded — regression noted,
      not eyeballed away.

### B4. Q5 / Q32 on the real pack

- [ ] Q5: SAVE→kill→LOAD exact on a PWAD/cluster map; strict
      profile load shows no Director state resurrection.
- [ ] Q32: Director arrivals / species pool / carry feel per
      map played — the real-map tuning evidence Q32 waits on.
- [ ] Smoothness re-check vs Phase A numbers; doorway/
      midtexture repeated on a PWAD map; music/SFX merged pack.
- [ ] Negative gate (laptop, once): rename one baked asset →
      `assemblePersonalRelease` fails in `verifyPersonalPack`
      naming it; restore → passes. Corrupt pack on device = red
      fatal screen, no audio focus held, never a picker (only
      if Glenn approves a deliberate bad bake; restore after).

### B5. Latch-fix regression spot-check (R20)

The defect needed an explicit host re-start during intermission,
which normal menu play may not expose. Spot-check what play
can reach; do not claim the host-API path from menu play alone:

- [ ] After a cluster exit → intermission, start NEW GAME /
      continue immediately and repeatedly (×3): every exit
      advances the campaign exactly once; no exit is swallowed
      (stuck on same map / intermission loop), no double-skip.
- [ ] LOAD an intermission save, then exit the next map:
      advances once to the correct following map.
- [ ] Record honestly: explicit `startStitchCluster` during
      intermission on a real pack remains **UNTESTED** unless a
      host entry point was actually exercised — JVM regression
      test at `fe64ecf` is the proof of record.

**Phase B pass = both clusters' modes reported with evidence,
opening/secret/rejoin routing correct, mid-cluster saves exact,
no swallowed/double advance, cold/ANR/save criteria as Phase A.**

## Phase C — Moto G 5G (2025) regression

Same signed-release APK files as A3/B (record SHA-256 once,
install that exact file — do not rebuild between devices):

```bash
MOTO=<moto-serial>
adb -s $MOTO install -r app-android/build/outputs/apk/personal/release/app-personal-release-signed.apk
bash scripts/device-acceptance.sh $MOTO ~/device-records/moto-op1-release
```

- [ ] Cold start ×3: loading, no ANR, title time recorded.
- [ ] A4 abbreviated + HD640/HD960/NATIVE feel, settings
      persist, save/load exact, audio focus, gamepad/keyboard.
- [ ] B3 routing spot-check on Moto (opening entry + E1M9
      return + rejoin entry); mode per cluster recorded again.
- [ ] Freedoom APK also installed once if time permits; Op1
      file required. Moto is regression, BLU decides smooth.

## Close-out

```bash
git checkout -- app-android/build.gradle.kts   # restore JVM placeholder
git status --short   # baked assets git-ignored; expect clean.
                     # Any .wad/.sntc/.apk showing = STOP, report.
python3 tools/qa/qa_validate.py --git-dir . docs/qa/runs/<file>.json
```

Record QA D15 one JSON per run: `docs/qa/runs/<date>_<sha>.json`
(template: `docs/qa/device-acceptance-template.json`) with head
SHA, APK SHA-256/size per phase, pack name, device
serials/models, tier/mode, 3 cold times per phase, ANR count,
per-cluster seam mode + evidence, latch spot-check result,
Q5/Q32 notes, and everything not run in `untested`. Attach the
`device-acceptance.sh` record dirs' text. Failures filed as
bugs with records attached, not waived.

**Report back:** head baked, per-phase pass/fail against the
criteria above, cold times (all runs), ANR count, tier/mode,
cluster modes + how determined, routing/save/latch results,
Q5/Q32 verdicts, APK hashes, record-dir paths, untested list.
No mode/routing claim without the observation behind it.

Rollback: revert this docs/template patch (no playsim/save
change). Device: reinstall previous APK; v15 saves will not
load in pre-v15 builds (typed reject — Q5 working, if copies
were kept; copy saves off-device before testing if rollback
matters).

## Explicitly untested until this package is run

Laptop bake at `708b6d2` (Freedoom and official/Op1); APK
install on either device; both-cluster prepare boot cost;
GRAFTED vs HOST_DRIVEN_FALLBACK per cluster on real packs and
denial reasons; opening/secret/rejoin routing on hardware;
mid-cluster and mid-rejoin save/load; explicit re-start during
intermission on a real pack; loading-screen/ANR behaviour;
DataStore async settings; BLU tier/governor smoothness; Q5/Q32
on hardware; audio focus/deck; doorway/midtexture on a real
panel; release signing end-to-end.
