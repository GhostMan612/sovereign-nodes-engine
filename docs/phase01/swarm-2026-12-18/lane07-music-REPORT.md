# Lane07 report — music deck wiring prototype

Base PR #11 @ `18e2f4e`, read-only. No main/PR edit, no payload.
All work in `~/workspace/swarm-all-2026-12-18/lane07-music/`.

## Delivered

- `MusicDeck.kt` — standalone dual-deck state/crossfade controller
  (proposed `engine-core/.../audio/MusicDeck.kt`): Hodges PSX Deck A
  normal/exploration (classic bleed ≈0.125), classic Deck B hard-wave
  punch-in (Hodges duck ≈0.125), BOSS floor, CALM/seam bleed,
  equal-power gains (`gainA²+gainB²=1`), integer-only state
  (mix permille, tic counters; no RNG/wall-clock/sim refs).
  Intensity score from awake/pain/kill counts with enter/exit
  hysteresis (≥60 sustained 18 tics / ≤25 sustained 105 + 175 dwell),
  director-wave/seam/boss immediate punch, attack/release/seam
  slews, map floor/ceiling clamp, same-lump no-restart, missing-deck
  fallback to surviving deck, ID24 line routing by catalog name,
  `CLASSIC_ONLY` inert mode, host `IntensityTracker`.
- `TestMain.kt` + `run.py` — plain-assert harness, **185 checks
  PASS** (compiled/run on VM JDK21 + Kotlin 2.2.10 embeddable;
  first run caught `*/` inside a KDoc catalog glob and cos(π/2)≠0
  endpoint — both fixed, endpoints snapped exact).
- `MusicDeckTest.kt` — JUnit mirror for the suite (not run under
  JUnit here; case-equivalent to the green harness).
- `SPEC.md` — current-state audit, ID24 music-line semantics,
  5-step wiring patch sketch, determinism proof obligations, gaps.

## Patch summary (proposed, not applied)

Add `MusicDeck.kt`+test; `AudioEngine` gains second deck player +
per-tic gains into existing single −1.5 dBTP limiter bus;
`MusicChange`/MUSINFO/director/pain/kill events route through
controller+tracker; `EngineHost` feeds per-tic sample + map
assignment from bake manifest; Simulator threads crossing direction
to MUSIC_CHANGE only (ID24-gated, anchor-safe in design, verify).

## Gaps (headline)

1. **No OGG/Vorbis player** — Hodges deck cannot render yet;
   pure-Kotlin decoder vs bake transcode vs MediaCodec is the
   blocking decision. Controller is format-agnostic.
2. ID24 lines today: not direction-aware (front-upper always),
   loop flag ignored by player, same-lump restarts. Spec'd fixes.
3. No seam/vista/boss signals in engine yet (Op1 pack unwired);
   trigger API ready, callers pending.
4. `PlayerPain` has no amount; thresholds/bleed/slews are
   by-ear starting values; finale −1.5 dBTP renders owed.
5. Glenn calls already open in Ops: Hodges set/rotation, default
   deck per mode, mashup vs crossfade (prototype = crossfade).

Cosmetic-only held by construction: controller reads host-fed
samples, emits commands/gains, nothing enters hash/save/demo;
existing hashed ID24 `currentMusicLump` untouched.
