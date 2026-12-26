# UltraDooM / Sovereign Nodes Engine — Round 13 integration

Date: 2026-12-20 (CST). Base `16baaf9` (R12 head, draft PR #11).
Glenn: "Next — Round 13 renderer + MegaDooM fresh, you choose
defaults." Flagged reports never read; both lanes implemented
fresh from repo specs, patch-only, shared clone untouched by
builders. Clean-room Route B: no Doom source consulted, no
WAD/music/pack payload in git, no BYO/import/SAF.

## Integrated

- **Lane01 renderer audit** (`Eyes.kt` audit-only, no renderer or
  golden change): closed two-sided line with no face texture
  audited clean while the renderer draws it as a checker wall.
  New finding kind `MISSING_CLOSED_FACE` for standable sides
  lacking both middle and upper when opening <= 0; the door
  sector itself stays silent. +1 test (case table).
  Triaged-not-picked: sky either-vs-both mismatch, SEALED_OPENING
  yOffset false positive, Boom translucent 260 audit blindness.
- **Lane02 MegaDooM host** (`MegaDooM.kt`): catalog manifest was
  regex/brace-scanned first-key-wins while the bake verifier is
  strict last-key-wins — a corrupt catalog could verify as one
  pack set and boot as another. Whole catalog now parsed with
  core `JsonParser`, exact key sets (unknown/"path" keys reject),
  duplicate envelope keys reject, embedded manifest re-serialized
  into unchanged `PackManifest.parse`. +2 tests.

## Verified at integration

- JVM suite **632/632**, 0 skipped (core+vanilla+ext 605 +
  tools-wad 27; manual kotlinc 2.2.10 + JUnit console).
  Base 629/629; +3 tests.
- Python: corpus-oracle + qa + scripts unittest discover OK.
- Anchor unchanged: no playsim files in diff; `5eefbb22…`
  tic 1244 HP 100 kills 5/17 replay match stands (in-suite).
- Corpus **0/8 — demo-sync NOT claimed**. D5 FULL **10823 parked**.
  Device **UNTESTED** (laptop bake → BLU B160V → Moto G owed).
  Android compile: CI evidence only.

## Rollback

Revert the R13 feat commit `b76eb38`: audit kind + catalog
parser revert; no save-format or playsim change.

PR #11 merge remains Glenn's call after CI green + independent review.
