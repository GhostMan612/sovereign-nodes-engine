# Lane09 MegaDooM loader audit — Round 3

Base: PR #11 head `db570da` (verified in shared clone, clean;
work isolated in `~/workspace/swarm-r3/lane09-megadoom/{pristine,work}`).
Scope: audit WAD-loader mode vs baked personal pack; loader =
baked pack selection only. NO BYO/import/SAF reintroduction
(Glenn, 15 Dec 2026: BYO knocked OUT, personal baked build,
straight to menu). Clean-room: no Doom source consulted, no
payload. No Drive/git actions. No execution-risk flag tripped.

## Audit findings (verified by grep/read at db570da)

1. **MegaDooM did not exist in code.** Naming locked 14 Dec 2026
   (UltraDooM = campaign, MegaDooM = WAD-loader/megawad, one APK)
   appears only in 3 docs; zero code. The only loader surfaces
   were the baked pack and the M11 import path (below).
2. **Baked personal pack is sound and fail-closed.**
   `PackManifest`/`PackLoader` (DemoApk.kt, Op1): manifest v2
   roles/order, exact asset set (unlisted file = error), sha256
   per file, exactly 1 IWAD first, basename-only names, start
   map proven from merged WADs before install, caps
   (96 files / 512 MiB). Personal flavor (MainActivity): baked
   assets only, failure = fatal screen, never a picker;
   `DemoScreen` only. Bake side: `scripts/bake-pack.sh` /
   `bake-demo-pack.sh`, laptop-only, payload git-ignored,
   `verifyPersonalPack` build gate.
3. **BYO/SAF still exists — public flavor only, compiled into
   personal as a dead branch.** `ImportWizard.kt` (core),
   `EngineHost.importWadWizard` (installs into `filesDir/wads/`),
   `MainActivity` SAF picker (`OpenDocument`, "Import WAD (SAF)"
   debug button) are reachable only via `EngineScreen`, which
   personal flavor never composes. Runtime no-BYO in personal
   holds; the code is still in the personal APK. This predates
   the 15 Dec knock-out (M4/M11 dual-mode licensing solve:
   PUBLIC = Freedoom + import). **Flag for Glenn/integrator:**
   docs claiming "no BYO/import/SAF anywhere" overstate — true
   for personal runtime, false for the tree/public flavor.
   Removing or flavor-splitting the import path is a Glenn call
   (it deletes the public-flavor story); this lane does not
   touch it and builds nothing on it.
4. **"LOAD WAD" menu row implied BYO.** ENGINE front door
   (`GameShell.mainMenuItems`) led with `LOAD WAD`, routing to
   CHAPTER_SELECT as a stub — no picker in core, but the label
   promises exactly what Glenn knocked out. Renamed to
   `MEGADOOM` in this patch (routing unchanged, placeholder
   phase until host catalog screen is wired).
5. **tools-wad CLI** takes file paths (dev/bake tooling, incl.
   hash-gated `svul-proof`); not a runtime loader surface, not
   in the APK. No change.

## What is wired (patch)

- `engine-core/.../game/MegaDooM.kt` (new): the MegaDooM loader
  contract. `MegaDooMCatalog` over baked packs only — each
  entry is a `BakedPack(id, title, PackManifest)`; `select(id)`
  resolves a slug id (`[a-z0-9][a-z0-9-]{0,63}`) to a catalog
  entry or fails closed; `load(id, assets)` delegates to
  `PackLoader` (exact-set + hash + start-map proof). No
  File/Uri/path/picker input exists in the API; a selection id
  cannot name a file (`.wad`, `/`, `content://` all rejected).
  Catalog construction rejects empty, >64 entries, duplicate
  ids, blank/overlong titles, and catalog-id != manifest-pack
  (menu cannot point at a different pack than loads). First
  entry is default (campaign pack bakes first); `menuRows()`
  renders title/start-map/WAD-count. A megawad = one more baked
  entry (IWAD + PWADs in override order); adding one means
  re-bake, never runtime import.
- `GameShell.kt`: ENGINE door `LOAD WAD` -> `MEGADOOM` (+
  comment stating baked-selection law). Demo/campaign menus
  unchanged (personal straight-to-menu intact).
- `MegaDooMTest.kt` (new, 6 tests, synthetic packs only):
  catalog/default/menu rows; select only baked ids; id can
  never be path/URI/filename (10 hostile ids, select+load);
  load through PackLoader with PWAD layer in merge; fail-closed
  on unlisted/missing/hash-altered assets; construction
  rejects empty/duplicate/mismatched/bad-id/blank-title.
- `GameTest.kt`: front-door assertion updated to `MEGADOOM`.
- This report (lane root + `docs/phase01/swarm-r3-2026-12-19/
  lane09-megadoom-REPORT.md` in patch).

Payload law: synthetic WADs authored in test code only; patch
contains no `.wad`/`.ogg`/`.mp3`/`.pk3`/PNG (verified by grep
on patch). No BYO/import/SAF added; added-lines grep clean
except the law statements themselves.

## Verified

- Isolated JDK compile (JDK 21.0.13.1+2 / Kotlin 2.2.10,
  engine-core/vanilla/ext + tools-wad main = 50 sources rc 0,
  all test trees = 41 sources rc 0 with -Xfriend-paths, the
  same fix R2 integration used for internal-access tests).
  Full suite **348/348** (342 base at db570da + 6 MegaDooMTest),
  0 failed/skipped, lane `suite.log`. Harness excludes
  app-android EngineHost (no Android SDK on VM); no test in
  the JVM trees imports it (verified by grep).
- Patch applies to `db570da` pristine: `git apply --check`
  OK in lane. Added-lines grep: no SAF/import surface in code
  (only report prose naming the audited path), no payload
  files in patch.

## Assumed

- Catalog shape: host bakes one manifest per pack and supplies
  per-entry assets at load; bake-script multi-pack output and
  the Android catalog screen are host/laptop legs, not specced
  here beyond the core contract. Entry asset namespacing in
  personal assets (subdir per pack vs prefixed names) is an
  integrator/bake decision — core never sees paths.
- `MAX_BAKED_PACKS = 64`, title cap 48: menu-shaped caps,
  adjustable without format change (no on-disk catalog format
  introduced).

## Untested

- Android compile/APK/device (no SDK on VM) — MegaDooM menu
  screen, per-entry asset reads, and pack switching in
  EngineHost are NOT wired; core contract + tests only.
- Bake scripts unchanged: they still bake a single pack;
  multi-pack bake is owed before a real megawad entry exists.
- Public-flavor import path untouched and untested here;
  finding 3 (dead-branch SAF in personal APK, doc overclaim)
  is flagged, not fixed — Glenn/integrator call.
- Demo-sync: corpus 0/8, not claimed. D5 parked 10823, untouched.

## Patch / rollback

`lane09-megadoom.patch` (lane root): MegaDooM.kt (new),
MegaDooMTest.kt (new), GameShell.kt, GameTest.kt, report doc.
Rollback: revert patch; no pack/save format touched, baked
pack and personal boot path byte-identical in behavior.
