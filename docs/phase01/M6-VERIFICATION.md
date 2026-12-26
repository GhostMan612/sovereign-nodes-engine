# M6 Verification — OPL Voices (Phase 01)

**Date:** 14 Dec 2026 · **Code commit:** `1694c3b` on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no CI, unmerged;
main `fef4d04` untouched)
**Authorization:** Glenn 14 Dec 2026 03:34 CST — "Build M6: OPL voices
next" (roadmap M6; D3 was B architecture, OPL later — this is later).
**Routing:** Codex Brain `vault/game-engine/game-audio-no-ndk.md`
first (voice cap, -1.5 dBTP hard ceiling, no blocking sim thread).

## Built

- **GENMIDI parser** (`engine-core/.../audio/Opl.kt`): documented DMX
  layout — `#OPL_II#` header, 175 records x 36 bytes (flags, fine
  tune, fixed note, two 16-byte voices; voice = 7-byte modulator,
  7-byte carrier, i16 base offset), 175 names x 32 bytes, total
  11908. Typed errors (TooSmall/BadMagic/Truncated), 500-case
  mutation fuzz. Freedoom 0.13.0 carries GENMIDI (11908 B) in both
  IWADs — verified by directory inspection; synthetic fixture in
  tests regardless.
- **OPL synth core**: operator state (phase + ADSR), waveforms 0-7
  generated from math, documented multiplier table, total level
  0.75 dB/step, sustain 3 dB/step, KSL dB/octave fit, EG
  sustained/percussive, AM tremolo / vibrato nominal, KSR rate
  scaling, modulator feedback (self-modulation, gain doubling per
  step), FM vs additive connection. 2-op voices; double-voice
  instruments render both voices (4-cent detune, labeled); 4-op
  basics (`OplFourOpVoice`: serial / parallel pairs / additive);
  rhythm-mode basics (`OplRhythmVoice`: BD/SD/TT/HH/CYM, standalone —
  bank percussion uses GENMIDI melodic channels, documented DMX).
- **OplVoiceBank** behind M5 `MusicVoiceBank`: melodic program
  instruments, channel 15 percussion = GENMIDI 128+(note-35),
  fixed-pitch honored, velocity/channel volume/pan/pitch-bend,
  36-note cap, deterministic, block-size invariant (tested).
- **B/OPL setting**: `AudioSettings.musicBank` (default SIMPLE_FM,
  M5 behavior unchanged); `AudioEngine.applyMusicBankSelection()`
  swaps bank keeping score position, OPL without GENMIDI falls back
  to B voices (never silent). Viewer O key toggles; Android
  DataStore `musicBank` read (code-complete, not compiled).
- **Door/pain/active events** (cosmetic, not in state hash, no
  playsim RNG): `DoorMoving` (open/close, blaze by speed >= 4 u/tic),
  `PlatformMoving`, `MonsterPain`, `MonsterActive` (deterministic
  stagger ~8 s, no RNG), `PlayerPain`. Positional via sector vertex
  centroid (`Simulator.sectorCenterUnits`, labeled approximation).
  Sound definitions for door/blaze/platform/pain/active groups with
  fallbacks.
- **Tools**: `tools-wad audio ... [opl]` optional bank arg; always
  renders/writes A/B music (`music-b.wav`, `music-opl.wav`) and
  prints both hashes/peaks + GENMIDI availability.

## Verified

- **Tests 84/84** (engine-core 76 incl. 7 new OplTest,
  engine-vanilla 2, engine-ext 1, tools-wad 5), JUnit Platform
  Console, manual kotlinc (Gradle daemon/test-worker IPC broken in
  VM sandbox; `./gradlew test` laptop/CI leg still owed). Note:
  manual tools compile needs engine-ext on classpath (Gradle
  declares it); m6 work script fixed accordingly, repo unaffected.
- **Freedoom E1M1** (`e1m1-complete.txt`, skill 2, OPL selected):
  GENMIDI available, bank `opl-genmidi`; A/B 10 s D_E1M1 render —
  B sha256 `00bc18ec...` peak 0.6593 (**identical to M5**, B path
  regression-free), OPL sha256 `16aae7f3...` peak 0.6740
  (-3.43 dBFS); 103 sound events (was 48 in M5 — door/pain/active/
  platform now audible), 0 missing; run peak 0.8300 (-1.62 dBFS,
  under ceiling); **playsim hash `c74e56cd...` identical audio
  on/off** (same as M3/M4/M5 completion hash).
- **Freedoom2 MAP01** (OPL): A/B D_RUNNIN — B `6a715a65...`
  (identical to M5), OPL `4303dca6...` peak 0.5931; cosmetic match.
- **Limiter re-verified**: 36 dense OPL notes at full velocity/
  volume through AudioEngine -> peak <= 0.8414, <= -1.5 dBTP.
- **Block invariance**: OPL bank output bit-identical at 1260- vs
  4410-frame blocks (release at exact sample boundary in fixture).

## Labels

- Verified: above, live this run.
- Assumed/approximations (labeled in code): envelope rate curves
  (exponential fits to documented ranges, not cycle-exact), KSL fit
  vs chip table, feedback nominal base, tremolo/vibrato depth,
  fine-tune linear mapping, double-voice 4-cent detune, velocity
  attenuation curve, FM index scale, sector-centroid positioning,
  active-sound stagger period. Timbre is OPL-shaped, not bit-exact
  silicon; no A/B against hardware claimed.
- Partial: rhythm mode not routed from bank (by documented DMX
  design); 4-op chain is a building block, GENMIDI double-voice is
  two 2-op voices (documented); no sustain-pedal handling.
- Untested/blockers: Android compile/APK/device audio (no SDK —
  laptop leg `docs/phase01/ANDROID-LAPTOP-LEG.md`), viewer sound +
  O toggle (headless VM), commercial IWAD GENMIDI/MUS (by rule;
  synthetic + Freedoom only), `./gradlew test`, demo byte-compat
  (D5 Glenn's), engine license (Glenn's), no CI so PR #11 stays
  draft/unmerged.

## Clean-room

OPL implemented from chip documentation and mathematics only. No
existing OPL emulator source (Nuked, DBOPL, or any other) and no GPL
Doom source consulted. Source log updated
(`docs/clean-room/SOURCE-LOG.md`, M6 rows).

## Rollback

Revert the M6 commits on feat/phase01-m0-kotlin-doom-scaffold;
main (fef4d04) is untouched. PR #11 stays draft/unmerged (no CI).
