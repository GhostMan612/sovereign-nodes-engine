# Music deck OGG route — MediaPlayer first, sovereign decoder later

Round 2, lane 01. Base PR #11 @ `31b1fb9` (suite 263, FULL 10823,
corpus 0/8, anchor `5eefbb22`). Glenn default (18 Dec 2026):
**OGG MediaPlayer first, sovereign decoder later.** Clean-room
Route B; no BYO/import; no WAD/music payload in git; personal bake
only. Direction unchanged from round 1: Deck A = Aubrey Hodges PSX
ambience (normal/exploration), Deck B = classic map track punching
in on hard waves, equal-power crossfade, cosmetic-only.

## Route as wired

```
bake (laptop):  scripts/bake-pack.sh <iwad> [pwad...] --music-dir <D_PSX*.ogg dir>
                -> app-android/src/personal/assets/music-<lump>.ogg
                   + pack-manifest.json entries role="music" (sha256)
pack load:      PackLoader verifies hashes exactly (fail-closed),
                Loaded.musicAssets: lump -> OGG bytes
host:           BakedMusicCatalog probes every track (OggProbe:
                page CRC, Vorbis id header, granule duration);
                invalid tracks are unavailable, never fatal.
                Router attaches ONLY if >=1 Hodges track is usable;
                otherwise legacy classic-full music, byte-identical.
map start:      catalog.assignmentFor(map, classicLump) ->
                AudioEngine.startDeckMap -> MusicDeckController
                StartDeck A (MediaPlayerDeck) + StartDeck B
                (MusicPlayer MUS/MIDI, loop flag honored)
per tic:        events -> IntensityTracker (pain/kill/director
                wave weight/named-elite latch); host
                deckOnTic(sim) derives awake + authored-boss
                read-only -> DeckFrame gains;
                gainA -> MediaPlayer.setVolume, gainB scales the
                classic render into the existing engine limiter bus
music lines:    ID24 MusicChange + MUSINFO route by catalog name
                (D_PSX/D_FIN/... -> A, else B; reset restores map
                assignment; same lump = no restart)
failure:        MediaPlayer error / start refusal ->
                markStreamFailed -> mix slews to classic-full,
                one retry next map (a bad track cannot silence
                Deck A for the whole pack). Classic sink refusal
                (lump present, score unparseable) slews the other
                way to Hodges-full. A music line naming a Hodges
                track the bake does not carry is ignored — the
                current Deck A track keeps playing. Never
                bleed-into-silence, never sim-visible.
mute/pause:     output state reaches Deck A on every path, not
                only render blocks: AudioEngine.render per block,
                EngineHost.syncDeckOutput on settings change
                (audio-focus loss, activity pause), phase change
                and every advance(). Deck A is audible only in
                PLAYING/AUTOMAP/ATTRACT; pause menu, intermission,
                finale and title freeze it exactly as the classic
                deck freezes (not rendered outside play). A deck
                started under pause re-asserts paused + gain 0.
                Activity destroy stops/releases both decks.
```

MediaPlayer specifics: `MediaDataSource` over the in-memory baked
bytes (minSdk 26, API 23+), `prepareAsync`, `isLooping` from the
deck command, USAGE_GAME/CONTENT_TYPE_MUSIC attributes matching
the AudioTrack sink, error listener handled (no system dialog).
No asset file, cache file, SAF, or picker anywhere in the path.

## Director/boss host feed (round 3, lane03)

Hodges is the default (NORMAL, classic at bleed). Classic metal
punches in only on: a HEAVY Director wave (>=6 spawns inside one
35-tic window, tranches summed -> HARD immediately; light waves
keep Hodges unless awake/pain/kill score sustains HARD alone), or
a boss fight (-> BOSS): an awake monster whose roster definition
carries `CombatRole.BOSS`, a live Icon spawner, or a named elite
latched from spawn until slain. Release uses the existing
hysteresis back to Hodges; assignment ceiling still clamps.
Tracker resets on map start/stop-all (no latch leaks across
maps). Awake means alive monster in CHASE/PAIN — `alerted` is
ambush-heard only and no longer feeds the deck. All integer/
boolean, no RNG/clock, read-only over sim: deterministic,
cosmetic only, hash/save/demo untouched (test-proven).
ASSUMED tuning: heavy threshold 6 (half the Director global
concurrency cap) and Baron counting as boss-tier via its roster
BOSS role — both Glenn by-ear calls.

## Honest bus limitation (this route)

MediaPlayer renders on Android's mixer, **outside** the engine
`Limiter`. The fleet -1.5 dBTP ceiling is therefore guaranteed
only on the classic+SFX bus while this route stands. Mitigation
in code: Deck A gain is capped by `STREAM_HEADROOM = 0.8414`
(the -1.5 dB factor) times music volume times crossfade gain.
That bounds Deck A alone; Deck A + engine bus summed by Android
can still exceed -1.5 dBTP in principle. Verification renders
per finale remain owed, and true one-bus limiting returns with
the sovereign decoder below. Do not claim the ceiling fleet-wide
until then.

## Sovereign decoder seam (later, specced not built)

The seam is `StreamDeckPlayer` (engine-core `DeckRoute.kt`):
`start(lump, loop) / stop / setGain / setPaused / playing /
lumpName`, fail-soft, host-thread, cosmetic. Two landing shapes,
either keeps `DeckRouter`/`AudioEngine`/host wiring unchanged:

1. **Pull decoder (preferred):** pure-Kotlin Vorbis decoder
   exposing `renderInto(out, frames, gain)` like `MusicPlayer`,
   plus a thin `StreamDeckPlayer` adapter whose `start/stop`
   arm/disarm it and whose gain is read by `AudioEngine.render`
   so Deck A PCM sums into the single limiter bus. `setGain`
   becomes a stored scalar; `setPaused` freezes the decoder
   cursor. This restores the -1.5 dBTP guarantee and JVM/headless
   verification renders.
2. **Push decoder:** decode-ahead thread + bounded ring buffer
   feeding the same render sum; only if pull decode CPU on
   BLU-class hardware proves too spiky per block.

Decoder acceptance criteria (when built): bit-exact-ish decode
vs a reference Vorbis decoder on synthetic + personal-bake
tracks (RMS/peak tolerance stated, not sample-identical unless
proven); gapless loop at granule-exact end; play-once stop;
seek-free start latency < 1 tic of audio; CPU budget measured
on BLU B160V + Moto G; fuzz-safe typed errors reusing `OggProbe`
framing/CRC; no NDK, no payload in git, clean-room from the
Vorbis I specification only. MediaCodec was the alternative
push route and is **not** chosen: Glenn default is MediaPlayer
now, sovereign later; MediaCodec adds async codec quirks without
restoring the one-bus guarantee.

## Determinism / cosmetic contract

Controller state is integer (permille mix, tic counters); router
gains derive from it; stream position is platform-owned and
never read back. Nothing enters `stateHash`, saves, or demos;
the hashed ID24 `currentMusicLump` is untouched. Audio off /
muted / no catalog / stream failed all leave playsim identical;
classic-only mode pins mix at classic-full. `MusicPlayer` now
advances position at gain 0 (ducked deck stays in sync) and
honors play-once (`loopEnabled=false` stops at score end).

## Open / Glenn calls

- Per-map Hodges assignment table + `D_PSX` rotation by ear
  (prototype: deterministic FNV-1a rotation over sorted catalog).
- Default deck mode per game mode (DUAL assumed; CLASSIC_ONLY /
  HODGES_ONLY available), bleed/slew/threshold tuning by ear.
- Seam/vista signals still have no engine callers (trigger API
  ready from round 1; Op1 connective data pending). Boss/heavy
  feed wired round 3 lane03 (below).
- ID24 direction-aware lump selection still spec-only (round-1
  SPEC item 1); loop flag + no-restart are now implemented.
- Device proof owed: MediaPlayerDeck + EngineHost wiring are
  not compiled on the VM (no Android SDK); laptop build, then
  BLU/Moto listen test incl. Bluetooth path and audio focus.
