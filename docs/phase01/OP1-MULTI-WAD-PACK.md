# Op1 multi-WAD pack runtime (18 Dec 2026)

Gap closed (code-complete, device proof still owed): the demo APK
baked one `demo.wad`; an Op1-style pack (IWAD + PWAD) now bakes,
verifies, merges, and runs through the same merged `WadFile` the
single-WAD path used. Personal baked only — no BYO/import/SAF in
the personal flavor, no WAD/music/pack bytes in git or Drive.

## Manifest v2

`pack-manifest.json` files carry roles; list order IS load order:

```json
{"name": "00-iwad.wad", "role": "iwad", "sha256": "..."},
{"name": "01-pwad.wad", "role": "pwad", "sha256": "..."},
{"name": "attract.sntc", "role": "attract", "sha256": "..."}
```

Fail-closed rules (`PackManifest.validate` + Gradle
`verifyPersonalPack`, same rules both sides): exactly one IWAD and
it is the first WAD; PWADs after it in override order; at most one
attract, required when `attractTics > 0`; basename-only unique
names; asset set exactly equals manifest set (stale bake files are
an error); SHA-256 exact. v1 manifests (no role, `demo.wad` +
`attract.sntc`) still parse with inferred roles.

## Runtime

- `PackLoader.load` (engine-core, pure JVM): parse + verify, parse
  each WAD in order, `WadParser.merge` (later lumps win), prove the
  start map loads from the merge and the attract decodes — before
  the host installs anything. IWAD-role magic mismatch is fatal;
  PWAD-role with IWAD magic is a recorded warning (old mods), order
  stays authoritative.
- `EngineHost.loadBakedPack` installs the merged WAD (map,
  graphics, audio, DEHACKED/ID24, music all read it);
  `EngineHost.loadWads` is the same merge for non-pack callers.
  `MainActivity` opens exactly the manifest-listed assets — no
  hardcoded `demo.wad`.
- Merge semantics fixed where last-wins was not actually true:
  - Graphics merges TEXTURE1/TEXTURE2 definitions across files;
    each definition keeps its own file's PNAMES (patch indices are
    per-file). Previously a PWAD TEXTURE1 orphaned every IWAD
    texture (checkerboard) — the standalone-PWAD symptom.
  - Sprite lookup scans the merged directory backwards (PWAD
    sprite overrides IWAD sprite).
  - Flat lookup picks the latest definition across namespaces.
  - DEHACKED/ID24HACKED: every lump applies in directory order,
    not just the last.
  - MapLoader already took the last map marker; the PWAD map group
    stays contiguous in the merged directory.

## Bake

```bash
scripts/bake-pack.sh <iwad> [pwad...] [--map E1M1] \
  [--script docs/phase01/scripts/e1m1-complete.txt] \
  [--pack ultradoom-op1]
```

Records the attract against the merged pack (`tools-wad walk
<iwad>+<pwad>`, replay `match=true` gate), clears the previous
bake, writes `00-iwad.wad`, `01-pwad.wad`, ..., `attract.sntc`,
v2 manifest into git-ignored `app-android/src/personal/assets/`.
Then the usual laptop leg: template swap,
`assemblePersonalDebug`, sideload, BLU/Moto checklist.

## Known gaps / not claimed

- Android compile/APK/device UNTESTED on the VM (no SDK); first
  laptop compile may surface template/Gradle issues.
- Whole pack is read into memory as bytes + parsed lump copies
  (~2x pack size peak). Fine at IWAD+PWAD scale; no mmap/streaming.
- No PK3/ZIP, no UDMF, no GL-node (GL_E1M1) or BEHAVIOR/SCRIPTS
  handling beyond current MapLoader; PWADs needing those still gap.
- TEXTURE2-only PWADs merge by the same path; animated texture/flat
  tables (ANIMATED/SWITCHES) remain last-lump-wins, not merged.
- Attract seed is fixed 42 by tools-wad walk; manifest `seed`
  drives NEW GAME only.
- D5/demo-sync unchanged: corpus 0/8, never claimed.
