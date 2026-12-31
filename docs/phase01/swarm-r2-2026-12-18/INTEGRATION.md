# UltraDooM Round 2 — Integration record

Base PR #11 `31b1fb9` (suite 263/263, FULL 10823, corpus 0/8,
anchor `5eefbb22`). Glenn defaults: wire everything, Phoenix chooses
(Master documented placement, OGG MediaPlayer first, corpus oracle
clean prototype, Director brutal-but-fair, BLU smooth first).

## Lanes integrated (12/12)

01 Music/OGG MediaPlayer Deck A + DeckRouter + bake --music-dir
02 DirectorZones/elites wired, SNSV v14
03 ArenaPad gate/registry 3110-3112, Dwango5 pad data, fail-closed
   permission (no production caller yet — honest gap)
04 Master conflict resolved documented placement (workspace docs
   patched; validator 17/17)
05 Corpus oracle prototype + validator v2, MAP22 footer overturn,
   corpus still 0/8, demo-sync NOT claimed (tests 16/16)
06 StitchMask E1M4+E1M5 (automap wiring still owed)
07 Android BLU-first device package, signing script (device untested)
08 Eyes stuck false-positive fix
09 SVUL in-engine proof, thing 3113
10 Save/seam production, seam codec v2, atomic load
11 Harness v0.3 live emission in ~/workspace/swarm-harness
   (candidate, 18/18 tests, not yet run in a real swarm)
12 Docs/status/decision queue (defaults applied by integrator)

## Conflict resolutions (integrator)

- Audio.kt: director telegraph/elite events merged into music
  lane's DirectorWave deck-router block; elite spawn also punches
  deck intensity.
- SaveGame.kt: SNSV v14 (director) + SEAM_BLOB_KEY (seam) coexist;
  seam blob rides extension-blob mechanism.
- EngineHost.kt: seam buildSimulator/commitSimulator split merged
  with director elite naming (position.namedElite + NG+ tier on all
  paths) and music deck start in commitSimulator.
- Thing numbers: 3110/3111/3112 ArenaPad, 3113 SVUL. No collision.
- Reviewer H2 fix: zone-director state now records chapter/elite/
  NG+ (dzs1 lines 15-17, legacy 15-line parses) so seam saves load
  across chapter boundary; regression test
  seamSaveRestoresAcrossChapterBoundary.

## Verification (VM, JDK21/Kotlin 2.2.10)

- Suite **342/342** (263 base + 79 new incl. H2 regression),
  52 production sources compile (EngineHost via JVM stubs for
  AudioTrackSink/MediaPlayerDeck; Android compile untested, no SDK).
- E1M1 anchor unchanged: tic 1244, HP 100, kills 5/17,
  levelComplete, hash `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`,
  replay match.
- Eyes: 15 captures, contact sheet read, textured/automap legible/
  exit switch; 2 stuck events (script pauses).
- Python: corpus-oracle 16/16, Master dual-door 17/17, harness 18/18.
- Independent reviewer (builder != reviewer): conflict resolutions
  verified; H2/M1/L1 findings fixed pre-commit (see above, docs
  updated, harness README/manifest regenerated).
- No WAD/OGG/music payload in diff; no BYO/import/SAF added.

## Honest gaps

Android compile/APK/device UNTESTED (laptop BLU/Moto leg).
ArenaPad/StitchMask no production caller yet. Music boss tier not
host-fed. Corpus 0/8, demo-sync not claimed. D5 parked FULL 10823.
