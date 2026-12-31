# Lane01 MusicDeck+OGG Round2 — REPORT

Base PR #11 `31b1fb9` (suite 263, FULL 10823, corpus 0/8, anchor
`5eefbb22`). Shared clone read-only, untouched. No Drive/git push.
Patch: `lane01-music.patch` (15 files, +1367/−19, 77,180 B,
sha256 `e4d7c04dcb89430b013f03719e769cbbbf41dae326cd01775bb4b6b260998261`),
`git apply --check` clean against shared clone @ `31b1fb9`.
No `.ogg`/`.wad` payload in patch (grep-verified); `*.ogg` gitignored.

## Salvage verdict

Prior worker left a coherent, near-complete implementation
(DeckRoute/MediaPlayerDeck/pack role/bake flag/tests/doc) that had
**never compiled**: `DeckRouteTest.FakeStream.var gain` clashed with
`setGain(D)V`. Fixed (renamed `lastGain`), then closed wiring gaps
below. Synthetic OGGs in `work/music-src/` kept outside repo.

## What is wired (Glenn default: OGG MediaPlayer first, sovereign later)

- Bake: `scripts/bake-pack.sh --music-dir <D_PSX*.ogg>` →
  `music-<lump>.ogg`, manifest role `music`, sha256, fail-closed
  names/dupes/empty; stale music cleared per bake. No BYO/import.
- Pack: `PackRole.MUSIC`, naming/dup validation, cap 32→96
  (37-track catalog fits), `Loaded.musicAssets` hash-verified.
- Core (`DeckRoute.kt`): `StreamDeckPlayer` seam (sovereign Vorbis
  decoder drops in later, spec + acceptance criteria in
  `docs/phase01/MUSIC-DECK-OGG-ROUTE.md`), `OggProbe` (page CRC,
  Vorbis id header, granule duration, typed errors, never throws),
  `BakedMusicCatalog` (probe-at-load, deterministic FNV-1a
  assignment prototype), `DeckRouter` executing round-1
  `MusicDeckController` on both decks.
- Engine: classic gain scaled by `gainB` into existing limiter bus;
  intensity events (pain/kill/director) + host awake count per tic;
  ID24 `MusicChange` + MUSINFO routed by catalog name, loop flag
  honored (`MusicPlayer.loopEnabled`, play-once stops; gain-0 still
  advances so ducked deck stays in sync); no catalog = legacy
  classic-full, byte-identical path.
- Android: `MediaPlayerDeck` (MediaDataSource over baked bytes,
  prepareAsync, USAGE_GAME, handled error listener, stale-listener
  identity guards); host attaches only with ≥1 usable track.

## Gaps closed this restart

1. Lifecycle/phase pause: Deck A is off-bus, so output state now
   pushed on settings change (focus loss, activity pause — advance
   does not run then), every `advance()`, and per render block.
   Audible only PLAYING/AUTOMAP/ATTRACT; pause menu/intermission/
   finale/title freeze Deck A as classic freezes. Start-under-pause
   re-asserts paused+gain 0. Destroy stops/releases both decks.
   (Also fixed render-path settings overwrite dropping focus-pause.)
2. Missing-track music line ignored (current Deck A keeps playing),
   never deck-killing; catalog predicate wired from host.
3. Stream failure: fallback to classic-full + one retry next map
   (same lump included, `MusicDeckController.forgetDeck`).
4. Classic sink refusal slews to Hodges-full, never bleed-silence.
5. Attract mode feeds `deckOnTic` like play.

## Verified

- Isolated harness (`work/run_tests.py`, kotlinc 2.2.10/JDK21,
  engine-core+vanilla+ext main, core+vanilla tests): compile 0,
  **267/267 tests pass** (21 new: DeckRouteTest 17, MusicPackTest 4;
  base-in-this-harness 246 — not the full 263 suite definition).
  Log: `work/test-full.log`. First salvage compile timed out at
  570 s under swarm load; second exposed the `gain` clash; third
  green. No anchor/FULL/corpus claim re-run — cosmetic-only path,
  nothing writes playsim/save/demo state.
- `OggProbe` on real encoder files in `work/music-src/` (compiled
  class, not replica): D_PSX01 Ok(2ch, 44100, 132300 frames, 5pp),
  D_PSX02 Ok(1ch, 44100, 88200, 4pp).
- `bash -n scripts/bake-pack.sh` ok. Patch apply-check ok (above).

## Assumed

- DUAL mode default; NORMAL bleed/HARD punch-in tuning from round 1.
- Per-map Hodges assignment = deterministic rotation prototype
  until Ops table / Glenn rotation-by-ear.
- Intermission/finale/title freeze Deck A (parity with classic
  not rendered there) — Glenn may want finale music instead.
- Deck A gain cap `STREAM_HEADROOM=0.8414` (−1.5 dB factor)
  approximates the ceiling off-bus; **−1.5 dBTP is NOT guaranteed
  fleet-wide on this route** (MediaPlayer sums on Android's mixer
  outside the engine limiter). Restored by sovereign decoder.

## Untested

- Android compile (no SDK on VM): MediaPlayerDeck + EngineHost +
  MainActivity edits are review-only. Laptop build owed.
- Device: BLU B160V / Moto G listen test — MediaPlayer loop gap,
  Bluetooth path, audio focus, pause/resume, bake with real
  psxtcmus dir end-to-end (bake script not executed; needs WAD +
  gradle walk).
- Seam/vista/boss-active signals still have no engine callers
  (round-1 trigger API ready; Op1 connective data pending).
- ID24 direction-aware lump selection still spec-only.

## Rollback

Drop the patch; base has no music role and legacy path is the
no-catalog branch, so reverting is behavior-clean. Baked packs
without `--music-dir` are unaffected either way.
