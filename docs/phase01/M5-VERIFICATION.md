# M5 Verification — Sound + Music (Phase 01)

**Date:** 14 Dec 2026 · **Code commit:** `2e6610d` on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no CI, unmerged;
main `fef4d04` untouched)
**Authorization:** Glenn 14 Dec 2026 03:13 CST — "Build M5: B
architecture, OPL later" (D3 decided B; pluggable voices, clean-room
OPL+GENMIDI bank is a later milestone behind the same interface).
**Plan:** M5-1..M5-7 (sound+music plan, 14 Dec 2026). Codex Brain
`vault/game-engine/game-audio-no-ndk.md` routed first: ring-buffer
writer thread, voice cap, -1.5 dBTP hard ceiling.

## Built

- **M5-1 Audio core** (`engine-core/.../audio/Audio.kt`): `AudioSink`
  host interface (null/WAV/Android implementations), stereo mixer
  with linear resampling, per-voice gain/pan/pitch, priority channel
  stealing + singular replacement, soft limiter with hard guarantee
  |out| < 0.8414 = -1.5 dBTP (fleet Audio D2) on every render,
  16-bit WAV encoder for verification renders.
- **M5-2 SFX lumps**: DMX parser (u16 format/rate, u32 count,
  unsigned 8-bit samples), typed errors, 500-case mutation fuzz in
  tests; logical sound registry as data (weapon/pickup/player/door/
  monster sight+death groups) with fallbacks; missing lumps silent
  + logged, never fatal.
- **M5-3 Positional**: distance attenuation (full <=160 units,
  silence >=1200, linear between — labeled approximation), equal-
  power stereo pan from relative bearing, muffle gain factor
  (gain-only, no filtering — labeled). Simulator events drained
  per tic into sounds (weapon fire, monster wake/kill positional,
  pickup, death, teleport, locked door, switch, secret, level
  complete, director wave).
- **M5-4 Sequencer** (`audio/Music.kt`): MUS parser (event types,
  base-128 delays at documented 140 ticks/sec, controllers,
  percussion channel 15) **and** Standard MIDI parser (SMF 0/1,
  VLQ, running status, tempo map; Freedoom ships MIDI music,
  commercial IWADs MUS — both play). Sample-scheduled dispatch:
  render block size does not change output (tested). Score loops
  (loop point = start; MUSINFO loop points later, labeled).
  Map->music catalog as data (D_E#M# pattern + Doom II D_ table +
  title/intermission), MUSINFO-shaped overrides.
- **M5-5 B voices**: `MusicVoiceBank` interface; `SimpleFmVoiceBank`
  designed FM voices (program-family ratio/index/decay, original
  parameters, no GENMIDI read) + synthesized GM percussion
  (kick/snare/hats/toms/cymbals, deterministic LCG noise).
- **M5-6 Settings/shell**: music/SFX volume, mute, pause (silence +
  music frozen); Android `AudioTrackSink` (bounded queue, dedicated
  writer thread, drop-don't-stall), audio-focus handler, DataStore
  volume persistence, EngineHost per-tic drain + map music start —
  code-complete, NOT compiled (no Android SDK on VM). Desktop
  viewer optional javax.sound output, M mute (headless = silent).
- **M5-7 Tools**: `tools-wad audio <wad> <map> <script> <outdir>`
  runs script audio-off vs audio-on, fails on playsim hash
  divergence or ceiling breach; writes run.wav/music.wav/sound.log.

## Verified

- **Tests 77/77** (engine-core 69 incl. 9 new AudioTest,
  engine-vanilla 2, engine-ext 1, tools-wad 5), JUnit Platform
  Console, manual kotlinc (Gradle daemon/test-worker IPC broken in
  VM sandbox; `./gradlew test` laptop/CI leg still owed). Note:
  manual tools compile needed engine-ext on classpath (Gradle
  already declares it); stale-class masking in earlier manual
  script found and fixed in the M5 work script, repo unaffected.
- **Limiter**: 32 full-scale voices summed -> peak <= 0.8414,
  <= -1.5 dBTP; quiet signal near-identity.
- **Sequencer**: synthetic MUS and MIDI fixtures parse to same
  musical shape (note 69, 0.5s off); 1s score loops; output
  bit-identical at 1260- vs 4410-frame blocks.
- **Cosmetic proof (test)**: synthetic three-room sim, 350 tics
  with fire — state hash identical audio consumed vs not.
- **Freedoom 0.13.0 E1M1** (`e1m1-complete.txt`, skill 2, workspace-
  only data): DS census 69/69 parseable; D_E1M1 MIDI 130.6s,
  12,440 events, 10s render sha256 `00bc18ec...`, peak 0.6593
  (-3.62 dBFS); 48 sound events, 0 missing; run.wav sha256
  `c883405f...`, peak 0.8205 (-1.72 dBFS, under ceiling);
  **playsim hash `c74e56cd...` identical audio on/off** (same as
  M3/M4 completion hash).
- **Freedoom2 MAP01**: DS 109/109; D_RUNNIN MIDI 83.5s, 10s render
  sha256 `6a715a65...`, peak 0.5090; cosmetic hash match.

## Labels

- Verified: above, live this run.
- Assumed/approximations (labeled in code): MUS 140 ticks/sec,
  positional curve radii, muffle gain-only, FM timbres (B voices
  by design, not GENMIDI/OPL fidelity), pitch-bend +/-2 semitones,
  monster sound-group subset with generic fallback, loop=start.
- Partial: no door open/close mover sounds yet (switch/locked
  only; mover events not emitted by sim), no pain/active monster
  sounds (no sim events), import wizard unchanged.
- Untested/blockers: Android compile/APK/device audio (no SDK —
  laptop leg `docs/phase01/ANDROID-LAPTOP-LEG.md`), desktop viewer
  sound (headless VM), commercial IWAD MUS lumps (by rule; MUS
  parser verified on synthetic fixture only), `./gradlew test`,
  demo byte-compat (D5 Glenn's), engine license (Glenn's), no CI
  so PR #11 stays draft/unmerged.

## Rollback

Revert the M5 commits on feat/phase01-m0-kotlin-doom-scaffold;
main (fef4d04) is untouched. PR #11 stays draft/unmerged (no CI).
