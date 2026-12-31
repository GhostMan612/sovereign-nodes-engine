# Lane04 MegaDooM host screen + multi-pack bake — Round 4

Base: PR #11 head `463fecd` (suite 422/422; verified in shared
clone, read-only; work isolated in
`~/workspace/swarm-r4/lane04-megadoom/{pristine,work}`).
Scope: host screen model/UI wiring as feasible + multi-pack bake
script/manifest support. Baked-in only — NO BYO/picker/SAF added
anywhere (Glenn, 15 Dec 2026: BYO knocked OUT); hostile ids fail
closed; hashes fail closed. No WAD/music payload. No Drive/git
actions. No execution-risk flag tripped.

## What is wired (patch)

Core (`engine-core/.../game/MegaDooM.kt`, pure JVM):
- `MegaDooMCatalogManifest.parse`: baked `megadoom-catalog.json`
  v1 — `{"catalog":"megadoom","version":1,"packs":[{"id","title",
  "manifest":{...pack-manifest embedded...}}]}`. Fail-closed:
  bad marker/version, >1 MiB, >64 packs, entry without
  id/title/manifest, truncated JSON, and every
  `MegaDooMCatalog.create` rejection (duplicate/hostile slug id,
  id != embedded manifest pack, bad title). Titles now must match
  a menu-safe shape (printable ASCII, no quote/backslash, <=48)
  in `create`, so a title can never break catalog JSON or menu.
- `MegaDooMScreen`: host screen model — cursor over catalog rows
  (active pack `*`-marked), 7-row visible window paging for the
  320x200 menu, UP/DOWN wrap, CONFIRM -> `Select(id)` /
  `AlreadyActive(id)`, BACK -> `Close`, touch row (window-
  relative) -> confirm. No row/key/event can name a file.

Shell (`GameShell.kt`):
- New `GamePhase.MEGADOOM_SELECT`; demo (personal) menu gains a
  `MEGADOOM` row (index 1); ENGINE-door `MEGADOOM` now routes to
  the catalog screen instead of the chapter-select placeholder.
  No catalog installed = `NO BAKED CATALOG` toast, stay on menu
  (fail closed, never a picker).
- Confirm emits `ShellEvent.SelectBakedPack(id)` (slug id only);
  host reports `onBakedPackLoaded(id)` (-> skill select for that
  pack's start map) or `onBakedPackFailed(msg)` (stay on catalog
  screen, toast, previously installed pack still active).
  Touch taps map through the screen window.

Android host (UNTESTED compile/device — no SDK on VM):
- `EngineHost`: `installMegaDooMCatalog(catalog, activeId,
  assetsFor)` + `selectBakedPack(id)` — resolves id in catalog,
  reads exactly that entry's baked assets via the host supplier,
  hash-verifies through `PackLoader`/`catalog.load`, installs
  only on success via the same `installLoadedPack` path as
  single-pack boot (refactored, behavior-identical). Any failure
  keeps the current pack. `MEGADOOM_SELECT` renders via shared
  `Screens.drawMenu` + toast line.
- `MainActivity` personal boot: `megadoom-catalog.json` present
  = authoritative; default entry boots through the selection
  path, per-entry assets read from `packs/<id>/` (namespace
  derived from the validated catalog id alone, exactly the
  manifest's files). Catalog parse/default-load failure = fatal
  screen, no fallback. No catalog = legacy single
  `pack-manifest.json` boot unchanged, wrapped as a one-entry
  catalog (root assets) when its pack name is a valid slug, so
  the MEGADOOM row works for single-pack bakes too.

Bake (laptop only):
- `scripts/bake-megadoom.sh <spec>`: spec lines
  `id | TITLE | iwad [pwad...] [| bake-pack options...]`
  (template: `scripts/megadoom-spec.template.txt`; first line =
  default/campaign). Whole spec validated before any bytes bake;
  each pack baked by `bake-pack.sh --pack <id> --out <staging>`
  (attract recorded/replay-gated per pack; `--out` is new,
  refuses `/`, repo root, `$HOME`, `.`); catalog assembled +
  hash-verified in staging; personal assets swapped only after
  ALL packs verify (stale single-pack root files and old
  catalog/packs cleared at swap). Requires python3.
- `scripts/megadoom_catalog.py`: `check-spec` / `assemble` /
  `verify`. Mirrors core rules: slug ids unique <=64, menu-safe
  titles, manifest pack == id, basename files <=96, exactly one
  IWAD first, known roles, `music-<lump>.ogg` unique lumps,
  on-disk set EXACTLY the manifest set, sha256 exact; verify
  also rejects stale root payload beside a catalog and unlisted
  pack dirs. `scripts/test_megadoom_catalog.py`: 7 synthetic
  tests (spec hostile cases, assemble/verify, hash tamper,
  unlisted/missing, pack mismatch, stale root/extra pack).
- Build gate (`build.gradle.kts.template`, UNTESTED):
  `verifyPersonalPack` refactored to per-pack-dir verification;
  catalog mode verifies every `packs/<id>/` manifest hash-exact,
  slug ids, manifest-pack match, no stale root files, no
  unlisted pack dirs. Single-pack mode unchanged in behavior
  (plus `.ogg` now in the unlisted-file sweep).
- Assets README + `.gitignore` staging entries.

Payload law: synthetic WADs in test code only; patch contains no
`.wad`/`.ogg`/`.mp3`/`.pk3`/PNG. Added-lines grep: no
SAF/import/picker surface (only law-prose mentions).

## Verified

- Isolated JDK compile (JDK 21.0.13.1+2 / Kotlin 2.2.10,
  engine-core/vanilla/ext + tools-wad main = 53 sources rc 0,
  all test trees = 48 sources rc 0, `-Xfriend-paths`). Full
  suite **427/427** (422 base at `463fecd` + 5 new MegaDooM
  tests: catalog-manifest parse, hostile catalog shapes,
  screen nav/events, window paging/touch, shell flow incl.
  no-catalog toast + loaded/failed), 0 failed/skipped.
  `DemoApkTest` demo-menu indices updated for the inserted
  MEGADOOM row. Harness excludes app-android (no Android SDK).
- Python assembler tests **7/7** (`python3
  scripts/test_megadoom_catalog.py`, synthetic bytes only).
- `bash -n` both bake scripts; hostile spec (`../escape` id)
  rejected by `bake-megadoom.sh` before any bake (rc 1, nothing
  touched); missing spec rc 1.
- Patch applies to `463fecd` pristine: `git apply --check` OK
  (verified in lane before prune).

## Assumed

- Catalog format v1 embedded manifests + `packs/<id>/` asset
  namespace (R3 left namespacing to integrator/bake; this lane
  picks it — core still never sees paths, host derives namespace
  from validated id).
- Confirming a pack goes to skill select (immediate play);
  confirming the active pack does the same without reload.
- Spec word-splitting grammar (quote paths with spaces);
  bake options allowlist = bake-pack.sh flags minus
  `--pack`/`--out` (owned by the multi-pack script).
- python3 on the laptop bake path (WSL); assembler is bake-time
  only, never on device.

## Untested

- **Android compile/APK/device UNTESTED** (no SDK on VM):
  `MainActivity` catalog boot, `EngineHost.selectBakedPack`,
  MEGADOOM_SELECT rendering, gradle-template catalog gate, and
  a real multi-pack bake (needs Glenn's WADs + gradle attract
  walk per pack on the laptop) are wired but not run. First
  laptop leg: bake 2-pack spec, assemble personal, boot,
  switch pack from MEGADOOM row, confirm start map/music/
  attract follow the selected pack; corrupt one baked file and
  confirm selection fails closed keeping the current pack.
- Public-flavor import path untouched (R3 finding 3 stands:
  dead-branch SAF in personal APK is a Glenn/integrator call).
- Demo-sync corpus 0/8, not claimed. D5 parked 10823, untouched.

## Patch / rollback

`lane04-megadoom.patch` (lane root): MegaDooM.kt, GameShell.kt,
MegaDooMTest.kt, DemoApkTest.kt, EngineHost.kt, MainActivity.kt,
build.gradle.kts.template, bake-pack.sh, bake-megadoom.sh (new),
megadoom_catalog.py (new), test_megadoom_catalog.py (new),
megadoom-spec.template.txt (new), assets README, .gitignore,
this report. Rollback: revert patch; no pack/save format
touched, single-pack bake/boot path behavior-identical, a
catalog bake on disk would simply be ignored by reverted code
(re-run bake-pack.sh to restore single-pack assets).
