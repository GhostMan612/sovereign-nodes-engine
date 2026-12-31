# Lane 01 — Op1 multi-WAD pack runtime

Base: PR #11 head 18e2f4e, isolated copy in repo/ (main clone untouched, verified clean).
Patch: op1-multi-wad-pack.patch (11 files, +851/-115, applies clean to 18e2f4e).

## Design
Manifest v2 roles (iwad/pwad/attract/data), list order = load order,
v1 demo.wad manifests still parse (inferred roles). PackLoader (core,
pure JVM) verifies exact asset set + SHA-256, parses IWAD+PWADs in
order, WadParser.merge later-wins, proves start map loads + attract
decodes before host installs. EngineHost.loadBakedPack/loadWads;
MainActivity opens exactly manifest-listed assets. scripts/bake-pack.sh
<iwad> [pwad...] records attract against merged pack (tools-wad walk
iwad+pwad), clears stale bake, writes 00-iwad.wad/01-pwad.wad/... +
v2 manifest. Gradle verifyPersonalPack mirrors core rules + stale-file gate.

Merge-semantics fixes (last-wins was not true): Graphics merges
TEXTURE1/2 defs across files with per-file PNAMES; sprite scan
backwards; flat latest across namespaces; DEHACKED/ID24HACKED all
apply in directory order. MapLoader last-marker already correct.

## Tests
- Full JVM suite in lane copy: 214/214 (209 base + 5 new PackLoaderTest:
  merged later-wins map/texture/flat/sprite/music, IWAD texture survives
  PWAD TEXTURE1, legacy v1, structure fail-closed, hash/missing/unlisted,
  kind checks, missing start map). Log: test-run.log, harness run-tests.sh.
- Freedoom headless (freedoom1.wad IWAD + synthetic PWAD with own
  PNAMES/TEXTURE1 + BLOOD1 flat override), FreedoomPackProof.kt /
  freedoom-proof.log: merged 3166 lumps, overridden=3, IWAD texture
  AASTINKY + PWAD LANETEX resolve, flat override 55, E1M1 walk
  complete kills 5/17 HP100 hash 5eefbb22... (anchor unchanged),
  solo==merged state + frame hashes, replay match=true.
- tools-wad CLI walk iwad+pwad ('+'-joined) short script: match=true.
- bake-pack.sh: bash -n ok, manifest JSON simulated; NOT run end-to-end
  (needs gradlew tools-wad run on laptop).

## Gaps
Android compile/APK/device untested (no SDK); whole pack in memory
(~2x peak, no mmap); no PK3/UDMF/GL-nodes/BEHAVIOR; ANIMATED/SWITCHES
last-lump-wins not merged; attract seed fixed 42 in walk; D5 parked
10823 corpus 0/8, demo-sync not claimed. No WAD/music bytes in patch.
