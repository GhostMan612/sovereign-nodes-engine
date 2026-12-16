# UltraDooM Master Plan 02 — Bake Pipeline, Repo, and Drive Boundaries

**Date:** 15 Dec 2026
**Status:** Blueprint for Glenn's review. No clone edits, no WAD/music files
read, copied, or included.
**Companions:** `01-vision-two-flavors.md` (why/sequence),
`03-demo-apk-android-ux.md` (demo front door)
**Sources read:** `byo-import-audit-2026-12-15.md` (primary),
`ultradoom-demo-apk-wo-2026-12-15.md`,
`sovereign-doom-work-orders-dynamic-music-2026-12-15.md`,
`pure-kotlin-doom-engine-spec-2026-12-13.md`,
`lane-b-licensing-options-2026-12-15.md`,
`master-levels-hidden-placement-2026-12-14.md`.

Verified starting point (BYO audit, PR #11 head `3b7c8da`): **the bake
pipeline does not exist yet.** `personal`/`public` flavors are declared in
`app-android/android/build.gradle.kts.template` but differ in name only —
no flavor source sets, assets, manifest generation, validation task, or
signing split. `MainActivity` loads only `filesDir/wads/freedoom1.wad` and
always shows an Import WAD (SAF) button. `EngineHost` holds one in-memory
`WadFile`; `WadParser.merge()` exists but the host never calls it. Campaign
data (11 chapters, 21 branches) exists as data with no file inventory,
hashes, or load order; branch entry produces synthetic `BRANCH:<file>`
names that cannot resolve to a real map lump. This doc is the plan to
replace all of that with a fail-closed bake.

---

## 1. The five zones — what may live where

The pipeline is mostly a boundary discipline. Every artifact has exactly
one home; crossing a boundary in the wrong direction is a defect, not a
shortcut.

| Zone | Holds | Never holds |
|---|---|---|
| **GitHub repo** (`GhostMan612/sovereign-nodes-engine`, draft PR #11) | Engine/shell code, synthetic test fixtures, pack *schema* + recipe *template* (logical IDs only), manifest generator/validator code, docs, QA D15 records, source logs | WADs, music files, baked APK, signing keystore, local pack paths, generated pack manifest with private details, screenshots of commercial content |
| **Drive archive** (private folder `sovereign-nodes-engine`, ID `1xukJDtq8ooqkLyAZO2xFiqJqUWXq4_w3`) | Repo preservation: all-refs bundle, head zip, external-docs zip, README-HANDOFF; refreshed only on Glenn's go-ahead, download-back hash-verified | Personal pack, personal APK, keystore — the archive preserves *code and docs*, it is not a distribution channel |
| **Laptop bake vault** (Glenn's machine, outside the repo clone) | Glenn's assembled content folder, local pack recipe with real filenames, private release keystore, built personal APKs | Anything committed or uploaded; the vault is the only place content + key + APK coexist |
| **Phone** (app-private storage) | Installed APK (content inside it), saves, settings | Loose WAD/music files the player must manage; no SAF grants |
| **Brother handoff** | One signed personal APK, direct private transfer, version + pack hash communicated alongside | Public links, shared folders, Play listing |

Notes on the boundaries:

- The Drive archive verified at head `546e1d9` goes stale with every D5
  round; refresh is Glenn-gated (execution-risk flags tripped twice on the
  first upload) and is preservation, not release. A stale archive is
  acceptable; a personal APK on Drive is not.
- `.gitignore` already excludes `*.wad`/`*.pk3` etc. and no WAD/music is
  tracked (verified). The bake work extends ignore rules to the personal
  assets dir and any local recipe, but ignore rules are the second line of
  defense — the first is that the vault lives **outside** the clone, so a
  careless `git add -A` has nothing to grab.
- Hashes are safe to record (in the APK manifest, in QA records, in chat);
  file bytes and private paths are not. The repo recipe template names
  logical IDs (`chapter.ultimate`, `branch.attack`, …), never Glenn's
  filenames.

## 2. Pack recipe and manifest

### 2.1 Local recipe (vault only, hand-maintained)
One file in the vault mapping logical IDs to Glenn's actual files. Required
coverage (verified from campaign data): Ultimate Doom E1–E4, SIGIL,
SIGIL II, Doom II, No Rest for the Living, Plutonia, TNT, Legacy of Rust,
and 20 Master WAD files covering 21 levels (TEETH carries Express
Elevator + nested Bad Dream). Plus the personal ambience deck tracks with
chapter/map assignments. Actual filenames/variants on Glenn's machine are
**unverified** until the laptop inventory (§5, step 1) — the recipe is
written from that inventory, never guessed.

### 2.2 Generated manifest (in APK, build-generated, never hand-edited)
`pack-manifest.json` produced by the bake task from recipe + files:

```json
{
  "packVersion": 1,
  "packHash": "<sha256 of canonical manifest body>",
  "entries": [
    {"id": "chapter.ultimate", "kind": "iwad", "file": "<asset name>",
     "bytes": 0, "sha256": "<hex>", "maps": ["E1M1", "..."]},
    {"id": "branch.attack", "kind": "branch-pwad", "file": "<asset name>",
     "bytes": 0, "sha256": "<hex>", "maps": ["MAP01"],
     "base": "chapter.doom2", "host": "doom2/MAP02"}
  ],
  "chapters": [
    {"id": "sigil", "loadOrder": ["chapter.ultimate", "chapter.sigil"],
     "maps": ["E5M1", "..."]}
  ],
  "music": [
    {"id": "ambience.e1", "file": "<asset name>", "sha256": "<hex>",
     "assign": ["e1"], "loopStartMs": 0, "loopEndMs": 0}
  ]
}
```

Rules: assignment comes from the explicit recipe, not heuristic
classification (`ImportWizard.chapterHint()` misclassifies NRFTL/Legacy/
Master files today — verified — so heuristics become hints at most);
every entry carries size + SHA-256; chapter load order is explicit;
branch entries carry base dependency, host map, and the *real* map marker
inside the Master file (usually MAP01; TEETH's secret map for Bad Dream —
verify per file at inventory). Map lump names for SIGIL/SIGIL II/NRFTL/
Legacy come from the manifest, replacing the assumed names in
`CampaignMaps.mapName()` (verified assumed today). Legacy's two-episode
structure gets an explicit table (chapter select, finale detection,
secret exits, music mapping), not the current `mapCount=16` linear
assumption.

### 2.3 Build-time validator (fail-closed)
Gradle task `verifyPersonalPack`, wired into the personal flavor build:

- Personal build **fails loudly, naming the missing/mismatched entry**, if
  the vault dir property (e.g. `SOVEREIGN_PERSONAL_PACK_DIR`) is unset, a
  recipe file is absent, a hash differs from the recipe pin, an expected
  map lump is missing, or a logical ID is duplicated.
- Validation reuses `WadParser.parse()`/`detectGameMode()` on the actual
  files (build machine only) to verify map inventories against the recipe.
- Public/parked flavor never reads the vault property and must build with
  zero personal assets; asserted by APK entry listing in QA.
- After a personal build, `git status` in the clone is clean. If it isn't,
  the build is treated as failed regardless of APK output.

### 2.4 Packaging choices
- Assets land via the `personal` flavor source set mapping to the vault
  (or a generated assets dir under `build/`), so no content file ever sits
  in a tracked path. Demo phase (doc 03) uses the same mechanism with a
  one-level pack — full campaign is "more recipe rows," not a rewrite.
- WADs stored uncompressed in the APK (they are already dense; compression
  costs load-time CPU for little size win) — **assumed**, confirm by
  measuring the first real APK. No Play size constraints apply to private
  sideload; install/update size still matters for the brother handoff.
- One private release keystore in the vault, outside the repo. Same
  `applicationId` + signature across versions so updates install over the
  prior build and preserve saves on both phones. Keystore loss = brother
  must uninstall/reinstall and lose saves, so the vault backup of the
  keystore is Glenn's call to make deliberately (never repo/Drive).

## 3. Runtime pack loader

Replace the single-WAD host with `CampaignPack`:

- **Startup (personal):** open baked manifest from assets, verify presence
  of entries (full hash check on first run/debug only — hashing the whole
  pack every launch is waste), go straight splash → title. Missing/corrupt
  pack = clear fatal screen with the entry ID; **never** an SAF fallback,
  never an import button. The personal UI has zero BYO surface; the
  `filesDir/wads/freedoom1.wad` check and `OpenDocument` picker are
  removed from the personal path (kept only if a future public flavor
  decision revives them, behind a flavor check).
- **Chapter routing:** `startMap(chapter, mapIndex|branch)` resolves
  through the manifest: ordered WAD list per chapter (shape only — E1–E4
  from Ultimate base; SIGIL/SIGIL II over Ultimate; Doom II base; NRFTL
  over Doom II; Plutonia/TNT own IWADs; Legacy over its required base),
  merged with existing `WadParser.merge()` later-wins semantics, cached
  per chapter, prior chapter evicted to bound RAM. The whole campaign is
  **never** merged into one `WadFile` (MAP01 collisions everywhere, memory
  blow-up — the current parser copies every lump into memory).
- **Branches:** entry loads the Master PWAD over its correct base (Doom II
  roster generally; Black Tower in Plutonia host context, Titan pair in
  TNT, TEETH in NRFTL context, per locked placement), exit returns to
  host-next map with carryover intact. Synthetic `BRANCH:<file>` names
  disappear from the host path.
- **Chapter boundaries** E4→SIGIL→SIGIL II→Doom II→NRFTL→Plutonia→TNT→
  Legacy swap merged sets without losing carryover, director state, or
  mode (Classic/Continuous/Power Fantasy, Hell Escalates).
- **Saves** record pack hash + chapter/branch logical IDs. Loading a save
  from an older pack warns explicitly instead of silently starting the
  wrong map (today saves store map name/position only — verified gap).
- **Music deck:** ambience tracks are manifest entries; decoder path
  (`MediaCodec`/`MediaExtractor`) feeds the same PCM mixer so the
  `-1.5 dBTP` limiter in `AudioEngine.render()` governs crossfades — no
  separate `MediaPlayer` bypass. Intensity signal (awake monsters, recent
  damage/kills, health, boss flags) is cosmetic-side only with hysteresis
  and minimum dwell; playsim hash identical audio on/off. Classic deck
  stays WAD MUS/MIDI via `MusicCatalog`, with per-chapter overrides where
  `lumpForMap()` currently returns the Doom II table or null. Settings:
  Dynamic / Classic only / Ambience only / Off, persisted. (Design detail:
  dynamic-music WO-12…WO-14; defaults per mode are Glenn's call.)

## 4. Acceptance

Build-time:
- [ ] Personal build with vault absent/incomplete fails naming the entry;
      with complete vault succeeds and emits manifest covering 11 chapters,
      21 branches, every expected map lump.
- [ ] Parked/public build (if compiled) contains zero personal assets —
      APK listing asserted and recorded.
- [ ] `git status` clean after personal build; no WAD/music/keystore/
      private-path manifest tracked; secret scan of the diff clean.
- [ ] APK size + SHA-256 + pack hash recorded in QA D15 JSON
      (`docs/qa/runs/<date>_<sha>.json`, one file per run).

Runtime/device (Moto G 5G 2025 primary, brother's device second):
- [ ] Fresh install → splash → title → New Game → E1M1, zero prompts.
- [ ] Every chapter selectable/enterable at its first map; finale
      transitions cross every chapter boundary with carryover per mode.
- [ ] Every Master branch enter/exit round-trip incl. nested Bad Dream;
      undiscovered branches marked as such in chapter select after host
      chapter (per locked placement rules).
- [ ] SIGIL/NRFTL/Legacy real map names and music verified on device.
- [ ] Dynamic music: calm ambience → combat crossfade to classic → decay
      back, no flapping, limiter ceiling held, pause/audio-focus clean.
- [ ] Save/load across chapter boundary and inside a branch; pack-hash
      mismatch save warns; update APK over old install keeps saves on
      both phones; version + pack hash visible in Settings/About so both
      players can confirm same build.
- [ ] Airplane mode full session; no network permission requested.

Tests to add (synthetic fixtures only, no commercial data):
- [ ] Manifest parser + recipe validator (missing file, hash mismatch,
      duplicate ID, missing map lump each fail with named entry).
- [ ] Chapter router + branch resolver tables; merge order; cache eviction.
- [ ] Save pack-hash mismatch behavior.
- [ ] Music intensity/crossfade cosmetic proof (sim hash identical).
- [ ] Flavor UI assertion: personal build has no Import affordance.

## 5. Sequence and dependencies

1. **Laptop inventory** (Glenn's files: names, sizes, hashes, map markers,
   ambience tracks) — private, vault-only output. Blocks recipe.
2. **Recipe + manifest generator + validator + flavor assets wiring**
   (fail-closed). Blocks any baked build; demo pack (doc 03) is the first
   consumer and proves the mechanism with one level.
3. **`CampaignPack` loader + chapter/branch routing + personal SAF removal.**
   Depends on 2; headless-testable with synthetic fixtures before real
   content is involved.
4. **Device campaign traversal acceptance** (§4 runtime). Depends on 3 +
   Android compile leg (doc 03 Tier 1) — the shell has never compiled, so
   first-compile fix loop is budgeted, not treated as surprise.
5. **Ambience deck + intensity crossfade.** Depends on 3; parallel-safe
   design, single-builder clone rule for code.
6. **Signed private APK handoff to brother** + update-over-install proof.
   Depends on 4; keystore discipline from §2.4.

Repo/Drive hygiene throughout: code and docs push to draft PR #11 (no
merge without CI green + clean or Glenn's named no-CI exception); Drive
archive refresh only on Glenn's go-ahead with download-back hash
verification; QA D15 record per device run with verified/untested labels
honest. License/CI remain Glenn calls that gate merging and any public
release, not the personal bake.

## 6. Open Glenn calls

- Exact vault folder/files for inventory (step 1 input).
- Dynamic-music defaults per campaign mode (proposal: Dynamic in
  Continuous/Power Fantasy, Classic-only in Classic).
- Keystore backup location/method (vault-only; deliberate choice).
- Whether the parked public/Freedoom flavor ever revives — until then it
  ships nothing and justifies no BYO code in the personal build.
