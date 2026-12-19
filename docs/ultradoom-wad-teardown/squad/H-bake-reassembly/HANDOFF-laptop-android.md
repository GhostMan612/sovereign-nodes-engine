# Op1 pack handoff — laptop bake + Android (exact commands)

Personal pack only. Never commit, never upload to shared/public storage,
never add a picker/import surface: content is baked in, app goes
splash → title → New Game → E1M1 with zero prompts.
Status labels: pack build + verifier **verified on VM 2026-12-16**;
laptop Gradle bake task and APK **untested — do not exist yet in PR #11**
(seam prototype head `4f35ef7` per squad brief). No APK claim is made here.

## 1. Transfer (private, direct only)

Copy the whole `op1-pack/` folder from the VM vault to the laptop bake
vault **outside the repo clone** (e.g. `~/bake-vault/op1-pack/` in WSL2)
by direct private transfer. Do not put it in the clone, Drive archive,
or any shared folder.

## 2. Verify on laptop (fail-closed, before any build)

```bash
cd ~/bake-vault/op1-pack
chmod 700 . data && chmod 600 DOOM.WAD OP1.WAD manifest.json manifest.sha256 \
  verify_pack.py HANDOFF.md data/*.json
python3 verify_pack.py .
# expect: PASS pack=ultradoom.op1.phobos-incursion packHash=<hash>
#         PASS files=11 iwadLumps=2306 iwadMaps=36 op1Maps=6 ...
# any FAIL line = stop, re-copy, do not build
sha256sum DOOM.WAD OP1.WAD manifest.json
```

Cross-check `packHash` against the evidence `pack-manifest.json` copy.
Mismatch = wrong/stale pack; stop.

## 3. Laptop bake wiring (work order, not yet implemented)

In an isolated clone/worktree of PR #11 (never the D5/main working copy
while lanes run), implement per master plan doc 02 §2–3:

- Gradle property `SOVEREIGN_PERSONAL_PACK_DIR` points at the vault pack;
  unset/missing/hash-mismatch **fails the personal build naming the entry**
  (reuse `verify_pack.py` semantics or port it to a `verifyPersonalPack`
  task wired into the personal flavor).
- Assets: `DOOM.WAD` then `OP1.WAD` (manifest `loadOrder`), plus
  `data/*.json` + `manifest.json`, stored uncompressed.
- Runtime: `CampaignPack` opens baked manifest, routes
  E1M1→E1M2→E1M3→(secret E1M9)→E1M4→E1M5 from `data/op1-sequence.json`,
  seam transit from `data/seam-transit.json` (preload at progress 0.5,
  checkpoint on destination entry), corpse/director from their data files.
  Missing/corrupt pack = fatal screen naming entry ID; no fallback picker.
- After build: `git status --porcelain` in the clone must be empty.

Build (once the bake task exists; flavor/task names to confirm in clone):

```bash
export SOVEREIGN_PERSONAL_PACK_DIR="$HOME/bake-vault/op1-pack"
./gradlew :app-android:verifyPersonalPack :app-android:assemblePersonalRelease
git status --porcelain   # must print nothing
sha256sum app-android/build/outputs/apk/personal/release/*.apk
```

## 4. Android install + smoke (Moto G 5G 2025 primary)

```bash
APK=$(ls app-android/build/outputs/apk/personal/release/*.apk | head -1)
adb devices
adb install -r "$APK"
PKG=$(aapt2 dump badging "$APK" | sed -n "s/.*package: name='\([^']*\)'.*/\1/p")
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
adb shell dumpsys package "$PKG" | grep -E "versionName|versionCode"
```

Acceptance (record QA D15 JSON `docs/qa/runs/<date>_<sha>.json`):
fresh install → splash → title → New Game → E1M1, zero prompts;
walk B001 blast-door transit E1M1→E1M2 (carry health/weapons, checkpoint
written, director budget reset, no spawn in chamber); E1M3 secret exit →
E1M9 → E1M4 rejoin, and E1M3 normal exit → E1M4 skip; death in Op1 →
restart at operation entry with corpse placed, keys not dropped;
E1M5 exit → operation boundary toll toward E1M6; airplane mode session;
pack hash in Settings/About matches manifest `packHash`.

## 5. Brother handoff

One signed personal APK by direct private transfer, with version +
`packHash` communicated alongside. Same applicationId + signature across
versions so updates install over the prior build and preserve saves.
Keystore stays in the laptop vault only — never repo, never Drive.
