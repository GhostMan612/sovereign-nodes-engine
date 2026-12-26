# Lane07 — Music deck wiring spec (prototype, not wired)

Base: PR #11 @ `18e2f4e`. Isolated prototype; no main/PR-branch edit,
no music payload anywhere. Direction [LOCKED, Ops docs]: Deck A =
Aubrey Hodges PSX ambience, normal/exploration; Deck B = classic map
track, punches in on hard waves; equal-power crossfades; single
final bus ≤ −1.5 dBTP; cosmetic-only (audio on/off ⇒ identical
playsim hash).

## What exists today (verified by code read, 18 Dec 2026)

- `audio/Audio.kt`: `AudioEngine` owns ONE `MusicPlayer`, positional
  SFX `Mixer`, `Limiter` ceiling −1.5 dBTP applied once after
  music+SFX sum. Cosmetic contract already documented + tested.
- `audio/Music.kt`: `MusicPlayer` = MUS/MIDI sequencer only
  (FM/OPL voices), always loops, hard start/stop, per-render gain.
  `MusicCatalog` map→classic lump; `MusicChanger` MUSINFO 14100+
  things with 30-tic delay (host-wired in `EngineHost`).
- ID24 music lines registered (`core/Id24.kt`): 2057–2062 loop,
  2063–2068 play-once, 2087–2092 loop-or-reset, 2093–2098
  once-or-reset (W1/WR/S1/SR/G1/GR each). Lump name from front
  upper texture, else back lower (`Simulator.musicNameFor`).
  `Event.MusicChange(lump, loop, resetToDefault)` → `AudioEngine`
  hard-switches `startMusic`, ignoring `loop`.
- `Simulator.currentMusicLump/Loop` are ID24-section **hashed** and
  saved. That is playsim-visible by design and stays.
- No OGG/Vorbis decoder, no second deck, no crossfade, no intensity
  signal, no seam concept in engine (Op1 pack runtime not wired).

## Prototype (`MusicDeck.kt`, standalone, 185 checks green)

Pure integer state machine; host feeds samples/triggers, executes
`DeckCommand`s, renders with returned gains. No sim import, no RNG,
no wall clock.

- Tiers/mix permille (0=Hodges, 1000=classic): CALM 20, NORMAL 80
  (classic bleed gain ≈0.125), HARD 920 (Hodges duck ≈0.125),
  BOSS 980. Gains equal-power: `gainA=cos(m·π/2)`, `gainB=sin(...)`,
  so `gainA²+gainB²=1` — mid-fade adds no +3 dB into the limiter.
- Score/tic: `min(awake,12)·10 + min(painEvents/s,4)·8 +
  min(kills/s,6)·6`. HARD enter ≥60 sustained 18 tics (~0.5 s);
  director wave / seam punch / boss enter immediately. Exit ≤25
  sustained 105 tics (3 s) AND ≥175-tic HARD dwell — hysteresis
  band 26–59 holds tier, no flapping. Boss floor holds through
  lulls until sustained quiet.
- Slew: attack 40 permille/tic (full punch ~0.6 s), release 8
  (~3.3 s), seam duck 20 (~1.4 s). Per-tic, so pause/mute (host
  stops calling) freezes the fade exactly like music position.
- Map assignment: names + floor/ceiling tier (Ops CALM/BOSS floor,
  spike ceiling) clamp tier. Same lump on map change = **no
  restart** (E4 reuse). Missing deck (bake manifest) never starts;
  mix falls back to surviving deck full — never bleed-into-silence.
- Triggers: `onSeamEnter` (B→bleed, A breathes, tier held),
  `onSeamExit(punchIn)`, `onVista` (A swell cap 140 tics, below
  HARD only), `onId24MusicLine` (route by catalog name:
  `D_PSX/D_FIN/D_CLUBD/D_CRDTS/D_PSEND*` → A, else B; reset
  restores assignment; loop flag preserved in command).
- Modes: `DUAL` (Continuous), `CLASSIC_ONLY` (Classic/VANILLA_STRICT:
  mix pinned 1000, seam/intensity inert), `HODGES_ONLY` (available,
  default per mode is a Glenn call).
- `IntensityTracker`: host-side rolling 1 s pain/kill counts +
  director-wave latch from existing events. Awake count host-read
  from `sim.things` (phase/alerted). Writes nothing back.

## ID24 music lines — required semantics vs current code

1. **Direction-aware lump selection (gap).** Ops seam grammar needs
   the far-threshold line to mean different things by crossing
   direction. Current `musicNameFor` always prefers front-upper.
   Spec: crossing front→back selects front-upper; back→front
   selects back-lower; missing/`-` on the selected side falls back
   to the other side, then to class semantics (loop-if-defined
   no-op / reset-to-default). `checkWalkTriggers` knows old/new
   position; direction = sign change of side test, threaded to
   `activate` as a cosmetic-only parameter used only by
   MUSIC_CHANGE. ID24-gated (`id24StatePresent`), so vanilla/D5
   anchor untouched; existing Id24SimTest upper-only fixture still
   passes via fallback.
2. **Loop flag honored (gap).** `MusicPlayer` always loops;
   play-once classes (2063–2068, 2093–2098) need a `loop` field on
   the player (stop at score end, emit nothing to sim).
3. **No same-lump restart (gap).** `startMusic` restarts even if
   the lump is already playing. Deck controller suppresses the
   command; host player should also guard.
4. **Reset restores deck assignment**, not just sim default lump:
   in DUAL mode reset = assignment A+B lumps; the sim's
   `currentMusicLump` reset target (UMAPINFO/default) remains the
   classic-side truth.
5. Reserved range respected: no new specials allocated in
   2048–4095. Seam/vista triggers are host/overlay data (director/
   connective), not new ID24 vocabulary, unless Glenn specs them.

## Wiring patch sketch (for integrator, not applied)

1. Add `MusicDeck.kt` → `engine-core/.../audio/`, test →
   `engine-core/src/test/.../audio/MusicDeckTest.kt`.
2. `AudioEngine`: second deck player behind a `DeckPlayer`
   interface — classic deck reuses `MusicPlayer` (MUS/MIDI);
   Hodges deck needs a streaming OGG player (see gaps). Render:
   `deckA.renderInto(out, frames, musicVol·gainA)`,
   `deckB.renderInto(out, frames, musicVol·gainB)`, + SFX, then
   existing single `Limiter` pass. Per-tic gain step is fine at
   35 Hz with slew rates above; sample-ramp inside block if zipper
   noise is audible on device.
3. `AudioEngine.consumeSimEvents`: `MusicChange` →
   `deck.onId24MusicLine(...)` + execute commands (instead of
   hard `startMusic`); `DirectorWave`/`PlayerPain`/`MonsterKilled`
   → `IntensityTracker`. MUSINFO `MusicChanger` output routes the
   same way (classic-side lump).
4. `EngineHost`: per tic after `simulator.tick`, build sample
   (awake = things alerted & alive), `deck.onTic`, store frame
   gains for render; map start → `deck.onMapStart(assignment from
   bake manifest/Ops table, availability from pack manifest)`.
   Classic mode → `CLASSIC_ONLY`. Seam/vista calls land with Op1
   pack wiring (no seam exists yet to call them).
5. Simulator: direction threading for MUSIC_CHANGE only (above).
   No deck state in `stateHash`/save/demo. Save/load: deck
   re-derives from assignment at NORMAL, fades from there —
   cosmetic discontinuity acceptable, playsim identical.

## Determinism proof obligations (integrator)

- Existing AudioTest cosmetic proof extended: same demo, deck
  DUAL vs audio off vs CLASSIC_ONLY ⇒ identical playsim hash.
- Deck frame replay test (in prototype) stays green.
- Anchor E1M1 `5eefbb22` unchanged (ID24 direction change is
  gated; verify anyway).

## Gaps / Glenn calls

- **OGG decode**: Hodges catalog is OGG (`psxtcmus.pk3`, 37 names);
  engine has no Vorbis decoder and pure-Kotlin/no-NDK is locked.
  Options: pure-Kotlin Vorbis decoder (sizeable), bake-time
  transcode to a format the engine streams (payload still
  bake-only, never git), or Android `MediaCodec` deck (breaks
  JVM/headless parity, device-only). **Decision needed before
  wiring Deck A render.** Controller logic is format-agnostic.
- Hodges source set + `D_PSX` rotation by ear; default deck per
  mode (Power Fantasy especially); mashup vs crossfade — already
  open Glenn calls in Ops docs; prototype assumes crossfade.
- `PlayerPain` event has no damage amount: score counts pain
  events. Adding amount is a cosmetic event-field change if
  finer intensity is wanted.
- Boss-active signal: no engine flag; host needs map/director
  data (finale/BOSS floor assignments cover authored cases).
- Thresholds/slews/bleed levels are starting values, tuned by ear
  on device (BLU/Moto + Bluetooth path untested).
- Verification renders per finale at ≤−1.5 dBTP still owed once
  Deck A can render; equal-power + existing limiter is the design
  guarantee, not a measurement.
