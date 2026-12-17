# UltraDooM Master Plan 07 — Dynamic Music: Hodges Ambience ↔ Classic Intensity

**Date:** 15 Dec 2026
**Status:** Blueprint for Glenn's review. No clone edits, no WAD/music files
touched or included.
**Companions:** `01-vision-two-flavors.md`,
`02-bake-pipeline-repo-drive.md`, `06-director-elites-roster.md`,
`08-level-generation-swarm.md`
**Sources read:** `01-vision-two-flavors.md`,
`sovereign-doom-work-orders-dynamic-music-2026-12-15.md` (WO-12…WO-14),
Doom-engine topic memory (M5 sound+music, M6 OPL, −1.5 dBTP limiter).

Claim labels: **verified** = checked in a source above, **assumed** = design
proposal in this blueprint, **untested** = needs a laptop/device run.
Verified today: single-track MUS/MIDI playback via pluggable FM voices and
clean-room OPL, positional SFX, −1.5 dBTP limiter, audio proven cosmetic
(playsim hash identical audio on/off). The intensity engine, dual deck, and
studio-stem pipeline below do not exist yet.

---

## 1. The concept, in Glenn's terms

Eerily slow cinematic ambience in the Aubrey Hodges PlayStation Doom style
while exploring; classic Doom music kicking in pumped when combat gets
hectic — **as if Doomguy's headphones switch on**. The room is dread; the
headphones are adrenaline. This doc formalizes that into three buildable
layers: an **intensity engine** that decides, a **dual deck** that
crossfades, and a **studio stem pipeline** that lets Glenn pre-mash the two
worlds in his own studio.

The fiction drives the engineering: ambience is *the place* (wide, low,
reverberant, never fully stops), classic is *the headphones* (narrower,
present, punches in fast, drains away slow). Every parameter below serves
that sentence.

## 2. Intensity engine (WO-12)

### 2.1 Signal

Intensity is computed cosmetic-side from recorded sim events only; it
never feeds back into the playsim (verified design constraint, M5/M6
cosmetic-proof pattern). Inputs (assumed weights, tuned by ear):

| Input | Contribution |
|---|---|
| Awake monsters targeting player | +0.06 each, capped +0.45 |
| Damage taken, last 5 s | +0.02 per 10 HP, capped +0.25 |
| Damage dealt / kills, last 5 s | +0.15 scaled by kill rate |
| Boss or named elite awake (doc 06) | floor of 0.85 while alive and aware |
| Director wave spawn event | +0.20 impulse (the headphones hear Hell arrive) |
| Player HP < 25 | +0.10 (desperation is intensity too) |
| Secret found | sting, no sustained change |
| No awake monsters, no recent damage | decay toward 0.10 exploration baseline |

### 2.2 Smoothing, hysteresis, dwell

Raw intensity is smoothed (assumed: attack time-constant ≈1.5 s, release
≈6 s — adrenaline rises fast, drains slow, matching the crossfade
asymmetry in §3). State machine with hysteresis and minimum dwell so the
music never flaps at a threshold:

| State | Enter | Exit | Deck behavior |
|---|---|---|---|
| CALM | < 0.30 | — | Ambience full, classic silent |
| TENSE | ≥ 0.35 | < 0.25 | Ambience + classic riff stem low (if stems exist, §4) or ambience darkens (low-pass opens slightly, sub pulse) |
| HECTIC | ≥ 0.65 | < 0.50 | Classic full, ambience ducked underneath |
| BOSS | boss/named-elite override | boss dead + 4 s | Classic full + boss stem/layer if provided; no exit to CALM mid-fight |
| STING | secret / key / elite kill | 2–3 s one-shot | Original foley/motif over current state, no state change |

Minimum dwell 4 s per state (assumed) except BOSS entry and HECTIC
punch-in, which are immediate — a Cyberdemon waking up does not wait for
a timer. Death, intermission, and menu are hard states outside the
machine: death cuts classic, ambience tail rings out; intermission plays
its own track per chapter data; menu/title uses ambience deck only.

### 2.3 Determinism

Intensity transitions are a pure function of the sim event stream, so a
replay reproduces the same CALM→HECTIC→CALM arc. Audio rendering itself
stays cosmetic: playsim hash identical with music Dynamic / Classic only /
Ambience only / Off, asserted in tests like M5/M6.

## 3. Dual deck and crossfade (WO-13)

### 3.1 The decks

- **Deck A — Ambience.** Streamed looped audio file (OGG/Opus, §4.3),
  wide stereo, long reverb send, low-passed when ducked. One ambience
  assignment per chapter/theme in campaign data (techbase dread, hell
  dread, SIGIL dread…), with per-map override. Ambience **never stops**
  during play; it ducks −12 dB (assumed) under HECTIC rather than
  muting — the room is still there outside the headphones.
- **Deck B — Classic.** The map's classic track via the existing MUS/MIDI
  sequencer (designed FM bank or OPL, player setting — verified M5/M6),
  or a baked audio render where Glenn prefers one (§4). Stereo narrowed
  ~30% with presence EQ (assumed) for the headphone fiction.

### 3.2 Crossfade rules

- **Equal-power curves** throughout; summed output through the existing
  −1.5 dBTP limiter (verified) so crossfades cannot clip.
- **HECTIC entry punches in:** 0.5–1.5 s fade, optionally with a faint
  original tape-start/click foley (never a sample of anyone's recording)
  — headphones slamming on. Where MUS tempo is known, the punch lands
  on the next bar line if that is ≤0.5 s away; otherwise immediate.
  Combat does not wait for music theory.
- **CALM return drains:** 4–8 s fade as intensity releases (§2.2 release
  constant), classic riff dissolving back into room tone.
- **TENSE is a blend, not a switch:** with studio stems (§4) the riff
  stem enters at −10 dB under ambience; without stems, ambience gets a
  sub-pulse layer and slight filter opening. Either way TENSE must be
  audible as *something is wrong* without spending the HECTIC payoff.
- **Loudness matched before mixing:** every deck asset carries measured
  integrated loudness (LUFS) in its metadata (§4.2); decks are gain-staged
  to a common target (assumed −16 LUFS integrated for ambience,
  −14 for classic, limiter ceiling −1.5 dBTP) so crossfades are musical
  events, not volume jumps. Glenn's analysis pack already measures
  BPM/key/LUFS (verified, Demucs Studio v2) — the pipeline reuses it.

### 3.3 Playback engineering (Android reality)

- Ambience streams from baked assets (no full decode into RAM); classic
  MIDI renders through the existing sequencer. Both feed one mixer with
  the SFX bus; music ducks −3 dB (assumed) under major SFX (BFG, boss
  roar) rather than competing.
- Audio focus, Bluetooth/headphone routing, and interruption handling
  follow platform norms; latency budget measured on Moto G in the Tier 1
  demo leg (doc 03) — music latency tolerance is generous, SFX is not,
  and the two buses must not share a buffer size that compromises SFX.
- APK size budget: ambience deck is the big line item. Assumed budget
  ≤120 MB total music in the personal bake (Opus ~64–96 kbps stereo
  loops, 2–4 min each, ~15–25 tracks); bake validator (doc 02) reports
  pack size per asset class so growth is a decision, not a surprise.

## 4. Studio stems — Glenn's mashup pipeline (WO-14)

### 4.1 The pipeline

Offline, in Glenn's studio, personal flavor (legal §6):

1. **Source:** classic track as MIDI/MUS from Glenn's WADs, rendered to
   stems through the engine's FM/OPL voices (or Glenn's own synths);
   ambience track from Glenn's collection.
2. **Separate where useful:** Demucs / RoFormer (verified installed,
   `~/workspace/demucs/`) to isolate elements of a reference mix Glenn
   wants to reuse in his own arrangement.
3. **Align:** analysis pack extracts BPM/key/LUFS/waveform (verified
   tooling); classic riff time-aligned to the ambience grid or
   deliberately left unquantized where the clash is the point — Glenn's
   ears decide, the pipeline just measures.
4. **Arrange as stems, not a bounce:** export a stem set per track —
   `bed` (ambience), `riff` (classic entry layer), `full` (classic at
   peak) — loop-pointed, so the engine crossfades *inside* one musical
   idea instead of between two strangers. This is what makes TENSE (§3.2)
   musical instead of a volume knob.
5. **Bake:** stem sets + metadata enter the personal pack through the
   doc 02 bake pipeline, fail-closed validator and all.

### 4.2 Metadata schema (assumed)

```json
{ "id": "amb_e1_hangar", "deck": "ambience", "chapter": "E1",
  "file": "music/amb_e1_hangar.opus", "loopStartMs": 4120,
  "loopEndMs": 118400, "bpm": null, "key": "D minor",
  "lufsIntegrated": -16.2, "truePeakDb": -1.8,
  "stems": null, "provenance": "personal-bake" }
{ "id": "mix_e1m1", "deck": "stemset", "chapter": "E1", "map": "E1M1",
  "stems": { "bed": "...", "riff": "...", "full": "..." },
  "bpm": 140, "key": "E minor", "lufsIntegrated": -14.1,
  "provenance": "personal-bake" }
```

`provenance` is load-bearing: `personal-bake` assets are rejected by any
non-personal build at bake time (doc 02 validator), and `original` assets
carry composer/source-log references for the public flavor.

### 4.3 Formats

Opus in OGG container for baked audio (small, loop-friendly, Android
decode support assumed — **untested** on target devices; fallback AAC/M4A
if a device leg fails). Loop points sample-accurate via metadata, with
short rendered crossfade tails where a loop cannot be made seamless.
MUS/MIDI stays sequencer-rendered (tiny, authentic, tempo-known for
bar-aligned punch-ins) unless Glenn bakes a specific render.

## 5. Settings and defaults

Player-facing (assumed defaults; Glenn call §8):

| Setting | Options | Proposed default |
|---|---|---|
| Music mode | Dynamic / Classic only / Ambience only / Off | Dynamic in Continuous + Power Fantasy; Classic only in Classic mode (original experience untouched) |
| Headphone fiction | On / Off (stereo narrowing, EQ, click foley) | On |
| Crossfade length | Short / Standard / Long (scales §3.2 times) | Standard |
| Volumes | Music / Ambience / SFX sliders, independent | Music 80, Ambience 80, SFX 100 |
| Classic voice | Designed FM / OPL | Designed FM (M5), OPL opt-in (M6) |

Settings persist via the same DataStore path as other settings (doc 03);
music mode is part of demo/save headers only as a cosmetic flag — it must
never affect replay validity.

## 6. Legal shape — personal bake vs. original public

This is the sharpest legal edge in the plan, so it is stated plainly.
**Not legal advice**; it is the project's content law (doc 01 §4).

- **Aubrey Hodges' PlayStation Doom recordings and Bobby Prince's
  classic compositions are copyrighted works** — compositions and, for
  the PSX tracks, recordings. Style is not copyrightable; melodies,
  arrangements, and recordings are.
- **Personal bake:** Glenn's own copies of Hodges tracks, classic
  MUS/MIDI from his WADs, and studio mashups/stems he makes from them
  are baked into the personal APK in the laptop vault (doc 02 zones).
  That APK goes to Glenn and his brother by direct private handoff
  only — never repo, never shared Drive, never Play, never a public
  link. Music files never enter git; the repo holds only the metadata
  *schema* and engine code. The bake validator asserts provenance tags
  so a personal track cannot silently ride into another build.
- **Original public flavor (parked):** ambience composed originally in
  that *style* — slow drones, distant metallic hits, minor pads, our
  own dread — plus Freedoom music and original foley. Same intensity
  engine, same dual deck, same stem pipeline run on material we own.
  Every public track carries a source log (composer, tools, samples —
  all original or freely licensed) and the build is asserted clean by
  APK listing + provenance scan, exactly like WAD content.
- **Sovereign Nodes flavor** inherits the public rule: original music
  only, genealogy-themed ambience composed for it. The Hodges deck
  never crosses into it, even as a placeholder.
- Demucs/RoFormer separation is a *tool* in Glenn's studio; separated
  stems of copyrighted recordings inherit the recording's status and
  stay personal-bake. Separation does not launder provenance.

## 7. Acceptance

- [ ] CALM→TENSE→HECTIC→CALM cycle in live play on device, no flapping
      at thresholds, dwell/hysteresis verified against scripted sim
      event streams (unit tests on the state machine, no audio needed).
- [ ] BOSS override enters immediately, exits only after boss death + 4 s;
      named-elite fights (doc 06) hold HECTIC floor.
- [ ] Punch-in ≤1.5 s, drain 4–8 s, equal-power, limiter ceiling
      −1.5 dBTP never exceeded in recorded output analysis.
- [ ] Playsim hash identical across all four music modes (cosmetic proof).
- [ ] One proof stem set end-to-end: studio arrangement → metadata →
      bake → device playback, seamless loop over ≥10 cycles, TENSE riff
      layer audible under ambience.
- [ ] Personal bake contains provenance-tagged music only in the vault
      path; `git status` clean after build; parked/public build (if
      compiled) asserted zero `personal-bake` assets.
- [ ] Loudness: deck assets measured, gain-staged to targets; no
      crossfade volume jump >2 dB perceived in recorded session review.

## 8. Open Glenn calls

1. Defaults (§5): Dynamic in Continuous/Power Fantasy, Classic-only in
   Classic mode — confirm or flip.
2. Ambience assignment granularity: per-chapter (proposed) vs. per-map
   for finale/branch maps.
3. Headphone click foley: characterful or gimmick? (Toggle exists
   either way; default is the question.)
4. First proof stem set: which map/track pairing gets the studio
   treatment first (E1M1 proposed — it is also the demo/attract map).
5. Public-flavor ambience: compose in-house with Glenn's studio
   (proposed) vs. commission — parked until public flavor revives.
