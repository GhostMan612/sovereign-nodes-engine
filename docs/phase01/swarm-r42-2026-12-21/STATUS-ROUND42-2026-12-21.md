# UltraDooM / Sovereign Nodes Engine — Round 42 integration

Date: 2026-12-21 (CST). Base `a27a844` (R41 head, draft
PR #11, JVM 819/819, Python 157/157, census GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117, denials 767, clusters 85,
k=0, corpus 0/8 demo-sync PARKED not closed, D5 FULL
10823 parked, anchor `5eefbb22…`). Feat `4708634`.
One lane integrated: audio (JVM). Glenn go-ahead flags
`call_01a29bb2058072e6bf26c746d0f7ca91` /
`call_01a29bb205a877518b222bed3197daa5`.
Doom2 lane FLAG-STOPPED on first inventory, new flag
`call_01a29bb275f675458bad239237ccba15` — excluded,
untouched, no patch; resume needs Glenn's fresh
go-ahead naming that flag. Flagged device lane
`call_01a299bf1a2c7737998fe18feac2888b` untouched. No
WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers. GREEN true-graft-only; airlock
NOT GRAFTED, labelled. PR #11 merge remains Glenn's
call — not merged.

## Lane audio — fail-closed NaN stack (Deck A/mixer/limiter/MUS-MIDI)

Root trap: Kotlin `Double/Float.coerceIn` returns NaN
for NaN input, so every volume/gain/pan/pitch guard in
the audio stack was fail-open for NaN. All such sites
now check `isFinite()` first and fail closed to
silence/0. Patch 7 files +525/−66
(audio/{Audio,DeckRoute,Music,MusicDeck,Opl,
SovereignOgg}.kt + new AudioFailClosedTest, 14 tests —
lane report said 13; integrator count is 14 @Test,
suite delta 819→833 confirms).

- **Limiter/bus (−1.5 dBTP)**: `Limiter.limit(NaN)`→0,
  `peakDbfs(NaN/negative)`→−Inf; TruePeakLimiter Inf
  sample no longer emits `Inf*0=NaN` past the ceiling
  or poisons the delay line (non-finite silenced before
  history); frames clamped to buffer;
  `AudioSettings.clamped()` NaN/Inf volume→0;
  `AudioEngine.render(frames<=0)` empty;
  `consumeSimEvents` drain cursor resets if the event
  list shrank (reset/new sim) instead of muting forever.
- **Mixer/DMX/positional**: NaN gain/pan/pitch, empty
  sample, sampleRate≤0 rejected+counted dropped (was
  immortal NaN voice / backwards OOB); gain clamped
  0..4 (negative was phase-inversion, no caller);
  render frames clamped, NaN sample data skipped
  per-sample, voice still finishes; `Positional`
  infinite/huge listener angle no longer hangs the
  ±180 normalization loop (modulo; non-finite geometry
  → gain 0); SoundBank parse cache bounded 1024;
  WavEncoder sampleRate clamped 1..384000.
- **MUS/MIDI**: MIDI header/track length wrap, unbounded
  VLQ (capped SMF 4 bytes), negative meta/SysEx length
  infinite loop, truncated channel events, high-bit
  data bytes, zero tempo — all typed `ScoreResult.Err`;
  MUS base-128 delay capped (5 bytes / 1 h per group),
  `scoreStart<16` rejected, primary-channel report
  capped 16; voice banks (SimpleFm+OPL) channel
  0..15/note/velocity/program/bend clamped, NaN gain
  silence; MusicPlayer bad channel/NaN times sanitized;
  GENMIDI i16 base-note offset clamped ±64 (was Inf→NaN
  PCM), fixedNote 0..127.
- **Deck A/OGG/router/cache**: BakedMusicCatalog
  defensive copies in/out (caller mutation no longer
  poisons cached track bytes); OggProbe first-packet
  accumulation capped 16 MiB (code-inspected, no test);
  Vorbis `float32_unpack` non-finite/huge lookup →
  typed BadSetup, expandEntry drops non-finite;
  SovereignOggDeckPlayer stale sampleRate/failed on
  refused start, `setGain(NaN)`, short-buffer
  renderInto duplication, NaN gain/PCM — fixed;
  DeckRouter NaN volume→0.
- **Deck controller/backwards tic**: inverted
  floor>ceiling tier bounds order-normalized (was
  `coerceIn(min>max)` throw); `scoreOf` counts clamped
  before multiply (Int.MIN_VALUE overflow → spurious
  HARD); negative slew / out-of-range permille
  sanitized; IntensityTracker monotonic effective tic
  (backwards tic resurrected aged-out signals), deque
  cap 1024, Director spawn sum capped (overflow-wrap
  never armed heavy punch-in); MusicChanger backwards
  tic restarts pending-change delay.
- Behavior changes (malformed input only; valid
  MUS/MIDI/OGG paths unchanged, full suite green):
  negative mixer gain now silence; truncated-final-track
  / high-bit-data / zero-tempo MIDI rejected; MUS delay
  >1 h per group rejected.
- Residual (labeled, not fixed): SoundBank cached
  FloatArray caller-mutable (mixer drops NaN → worst
  case silence); hostile 1M-entry Huffman codebook CPU
  bounded not measured; AudioEngine.eventLog unbounded
  (pre-existing host log); Android AudioTrackSink
  invalid sampleRate laptop/device leg.

## Census

Not re-measured (no producer/schema/bucket-rule
change). R38 schema/8 census stands: **GREEN 0 /
YELLOW 0 / YELLOW-AIRLOCK 111 / RED 117**, denials
**767**, clusters **85**, k=0.

## Tests (integrator-run)

- JVM full suite **833/833** (= 819 + 14 new
  `AudioFailClosedTest`; manual kotlinc-direct route,
  Gradle distribution unreachable from VM:
  engine-core+vanilla+ext 803/803, tools-wad 30/30,
  0 skipped; run from repo root with
  `-Dsne.repoRoot` — 6 repo-root tests fail without it,
  harness artifact not code).
- Python **157/157** (scripts 56, qa 43,
  corpus-oracle 58).
- `qa_validate` on `docs/qa/runs` after this filing:
  see QA JSON.

## Open / Glenn calls

- PR #11 merge: Glenn's call, not merged.
- Doom2 lane flag `call_01a29bb275f675458bad239237ccba15`
  untouched/excluded; device lane flag
  `call_01a299bf1a2c7737998fe18feac2888b` untouched.
- Device/real-WAD check owed at R42 head (audio on
  device, airlock walk/HUD), device UNTESTED R42 head.
- Corpus 0/8 demo-sync PARKED not closed, no DNA
  headers; D5 FULL 10823 parked; anchor `5eefbb22…`
  unchanged.
