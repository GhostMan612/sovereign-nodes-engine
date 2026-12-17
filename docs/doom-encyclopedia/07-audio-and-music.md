# 07 — Audio and Music

> **Encyclopedia navigation:** [Index](INDEX.md) ·
> [01 Timeline and maps](01-timeline-and-maps.md) ·
> [02 Monsters](02-monsters.md) ·
> [03 Weapons and items](03-weapons-and-items.md) ·
> [04 Mechanics and specials](04-mechanics-and-specials.md) ·
> [05 ID24, Boom and MBF21](05-id24-boom-mbf21.md) ·
> [06 Level design, seams and operations](06-level-design-seams-operations.md) ·
> **07 Audio and music** ·
> [08 Engine, D5 and glossary](08-engine-and-d5-glossary.md) ·
> [09 Sources and clean-room](09-sources-and-clean-room.md)

*Snapshot date: 16 December 2026. Clean-room documentation only: this chapter
describes formats, behaviour and design. It contains no source listings and no
copied emulator, engine or sound-library code.*

## How to read the labels

- **Verified** — built and exercised in Glenn's UltraDooM / Sovereign Nodes
  Engine work, or a documented property of a public format cited below.
- **Assumed** — a design decision or a behavioural approximation that has not
  yet been proved against hardware, a reference recording, or a device.
- **Untested** — written or specced, but not yet run in the environment that
  would prove it. In particular, **Android compile and on-device audio are
  untested: there is no Android SDK on the build VM**, so the Android shell and
  its audio path are code-complete at most, never device-proved.

## 1. Three layers, one mix bus

Doom audio is easiest to understand as three independent layers that only meet
at the final stereo mix:

1. **Sound effects (SFX)** — short sampled sounds: weapons, doors, lifts,
   monster sight/pain/death/active sounds, pickups, switches, splashes. In the
   classic WADs these are the `DS*` lumps (digital sound), with `DP*` lumps as
   the PC-speaker fallback set.
2. **Music** — a sequenced score, not a recording. The WAD carries note events
   (`D_*` lumps in MUS format, or standard MIDI in later practice); the engine
   synthesises them at play time through a voice bank.
3. **Ambience** — in vanilla Doom this layer barely exists (a few looping
   sector sounds aside). It becomes a first-class layer in Glenn's design:
   the Aubrey Hodges PlayStation Doom soundscape treated as a continuous bed
   under, and eventually against, the classic sequenced score (§8).

**Verified (built):** UltraDooM's audio stack as of the 16 Dec 2026 snapshot
contains DMX `DS*` sound playback with positional mixing, a MUS+MIDI sequencer,
a pluggable `MusicVoiceBank` with a designed FM bank (bank B) and a clean-room
OPL-style FM path driven by GENMIDI data, and a soft limiter with a
−1.5 dBTP ceiling. **Untested:** all of it on Android hardware.

The architectural rule that makes the rest of this chapter safe is stated up
front because everything else depends on it:

> **Audio is cosmetic.** Audio reads simulation state; it never writes it.
> Turning audio on, off, up, down, or swapping the voice bank must not change
> a single playsim tic, RNG draw, save game, or demo outcome. See §11.

## 2. DMX sound format and positional audio

### 2.1 The `DS*` lump

DMX was the DOS sound library used by the original engine; its digitised
sound format (format 3) is what the `DS*` lumps contain. Documented layout:

| Offset | Size | Meaning |
|---|---|---|
| 0x00 | 2 bytes, little-endian | Format number — must be 3 for digitised sound |
| 0x02 | 2 bytes, little-endian | Sample rate in Hz, usually 11025, occasionally 22050 |
| 0x04 | 4 bytes, little-endian | Sample count **plus 32 pad bytes** |
| 0x08 | 16 bytes | Leading pad, filled with the first sample's value |
| 0x18 | *n* bytes | Unsigned 8-bit mono PCM samples (128 = silence) |
| after samples | 16 bytes | Trailing pad, filled with the last sample's value |

The pad bytes are the classic trap: a reader that trusts the length field
literally plays 16 bytes of held DC at each end and produces a click or pop;
a reader that ignores the header entirely plays the header as noise. Correct
handling skips the 8-byte header and both 16-byte pads and plays exactly the
declared sample count minus 32. The PC-speaker `DP*` set is a different,
tone-sequence format with an assumed 140 Hz step rate; a modern engine may
ignore it, emulate it as a novelty mode, or map it onto square-wave beeps —
all cosmetic choices.

8-bit unsigned PCM at 11,025 Hz is audibly gritty by modern standards, and
that grit is part of the game's identity. Resampling to the device rate
(typically 44,100 or 48,000 Hz) should therefore be *clean but not
character-erasing*: linear or better interpolation to remove aliasing
staircase, without aggressive low-pass filtering that would turn a shotgun
into a pillow. Whether to add optional "crunch" preservation (nearest-sample
playback) is a user-facing flavour setting, not a correctness question.

### 2.2 Positional model

Vanilla positional audio is deliberately simple, and its simplicity is worth
preserving because players read the game through it:

- Every sound has an **origin** — usually a thing (monster, door, projectile)
  or a sector (for sector-origin sounds such as a moving floor). Sounds with
  no origin (pickups, player pain, UI) play centred at full volume.
- **Distance attenuation:** volume falls with distance from the listener
  (the player) between a near radius (full volume) and a far cutoff (silent),
  roughly linearly in the classic model. Sounds beyond the cutoff are not
  started at all — an important voice-saving behaviour in big maps.
- **Stereo separation:** the angle of the origin relative to the listener's
  facing becomes a left/right balance. A sound dead ahead or behind is
  centred; a sound at 90° left is hard left. The classic curve is a squared
  pan law, which keeps centre sounds from collapsing in loudness.
- **Channel budget and priority:** only a fixed number of voices play at once
  (eight in the classic DOS mixer). When a new sound arrives and every channel
  is busy, something must give: the lowest-priority, quietest, or oldest
  channel is stolen. Each sound definition carries a priority so that, say, a
  BFG firing is never stolen by a distant imp's idle noise.
- **Same-origin replacement:** a new sound from an origin that is already
  playing replaces that origin's previous sound instead of stacking. This is
  why a monster's pain sound cuts off its own sight sound, and why a door
  does not chorus with itself. It is also a subtle gameplay-information
  channel: one voice per monster keeps the soundscape legible.
- **Pitch variation:** some classic sounds are played with slight random pitch
  detune per instance. In a clean-room, replay-safe engine this randomness
  must come from a cosmetic RNG, never the playsim RNG (§11) — **assumed**
  design rule, verified in UltraDooM by the audio-on/audio-off hash proof
  described in §11.

What vanilla does *not* do: no occlusion by walls (a monster behind a closed
door is quieter only by distance, not muffled), no reverb, no Doppler, no
height cue. Those are legitimate `SOVEREIGN_EXTENDED` additions (§8 of
chapter 08 for profiles), provided they stay cosmetic and can be switched off
to recover the classic read. The PlayStation version, notably, did use its
SPU's reverberation for enclosed areas — precedent that reverb belongs to the
ambience layer, not to strict vanilla behaviour.

### 2.3 Events, not polling

The engine does not scan the world each tic asking "should something make a
noise?" Instead, the playsim emits discrete **audio events** (door started,
monster saw player, weapon fired, thing died) and the audio layer resolves
each event to a lump, an origin, and a channel. This keeps the dependency
one-way: playsim → events → audio. **Verified:** UltraDooM's M6 milestone
exercised exactly this path (door/pain/active events, 103 events logged on
E1M1) with the cosmetic proof intact.

## 3. MUS format

MUS ("Real Time Music", also called RTM or Game Music Format inside DMX) is a
compact, MIDI-like event stream created for DMX. Key documented properties:

- **Size limit 64 KiB** (65,536 bytes), imposed by 16-bit fields. A MUS lump
  that would exceed it simply cannot exist; long or dense MIDI files must be
  simplified before conversion.
- **Nine channels maximum:** channels 0–7 for melodic instruments, channel 8
  (the ninth) for percussion. The limit mirrors OPL2 hardware, which has nine
  two-operator voices — the lowest common denominator of 1993 sound cards.
- **Tick rate 140 Hz** in the Doom engine: one MUS tick lasts 1/140 s. Note
  durations are counted in these ticks, so tempo is baked into the event
  stream rather than expressed as a BPM meta-event.
- **Event vocabulary** is a reduced MIDI: note on (with optional velocity),
  note off, pitch bend, controller changes (volume, pan, modulation, sustain
  pedal, and a few others), program (instrument) change, and end-of-score.
  Running status and delta-time compression make it smaller than the
  equivalent MIDI file.
- **Looping** is by restart: when the score ends, the sequencer jumps back to
  the first event. There is no loop-point marker in vanilla MUS, which is why
  classic tracks are composed to loop from the top.

Music lumps are named `D_<name>`: `D_E1M1`, `D_RUNNIN`, `D_INTER` (intermission),
`D_INTRO` (title), `D_VICTOR`, `D_BUNNY`, and so on. The name, not the content,
is what map definitions reference.

## 4. MIDI

Standard MIDI Files (SMF) are the interchange format the music was composed in
(Bobby Prince's Doom and Doom II scores were composed on a Roland SC-55
General MIDI module, even though most players heard them through FM cards).
Vanilla Doom gained MIDI support in version 1.5 by converting MIDI to MUS
internally at load time — which means a "MIDI in a vanilla WAD" still obeys
every MUS limit above: nine channels, 64 KiB after conversion, percussion
remapped from MIDI channel 10 to the MUS percussion channel, and conversion
artefacts possible.

A modern clean-room sequencer should treat MUS and MIDI as two front-ends to
one event model:

- **Parse** either format into a common timed event list (note on/off,
  program, controllers, pitch bend), preserving per-channel state.
- **Schedule** sample-accurately against the audio clock, not the 35 Hz tic.
  Music must not quantise to tics; a 140 Hz MUS tick already subdivides the
  tic fourfold, and MIDI delta-times are finer still. The sequencer clock is
  an audio-clock concern and therefore cosmetic.
- **Voice allocation** is the bank's problem (§5): the sequencer says "channel
  3, program 29, note 64, velocity 100"; the bank decides what that sounds
  like and how many simultaneous notes it can sustain before stealing.
- **Controllers that matter:** volume (CC7), pan (CC10), expression (CC11),
  modulation (CC1), sustain pedal (CC64), pitch bend, and all-notes-off /
  reset behaviour at loop restart and track change. A sequencer that drops
  pitch bend or sustain will audibly mis-render real tracks.
- **Velocity and volume interaction:** DMX historically *clipped* note
  velocities to the music volume setting rather than scaling by it — a quirk
  a strict mode may reproduce and an extended mode should probably not.
  **Assumed:** UltraDooM treats this as a profile-gated quirk, not a default.

**Verified (built):** UltraDooM's sequencer accepts both MUS and MIDI lumps
(M5 milestone). **Untested:** long-session timing drift and loop-gap behaviour
on Android audio output.

## 5. GENMIDI and OPL FM synthesis

### 5.1 What GENMIDI is

`GENMIDI` is a WAD lump containing the instrument definitions DMX used to
program OPL FM chips (AdLib, Sound Blaster family). Documented structure:

- An 8-byte ASCII header, `#OPL_II#`.
- **175 instrument records** of 36 bytes each: the 128 General MIDI melodic
  programs plus 47 percussion instruments.
- Each record has a small header (flags, fine-tuning for the second voice,
  fixed-pitch note number) followed by **two 16-byte voice definitions**.
- Flags include **fixed pitch** (the instrument always plays one note —
  typical for percussion) and **double voice** (play both voice definitions
  simultaneously, detuned by the fine-tuning byte, for chorus-like thickness
  at the cost of two hardware channels).
- After the records come 175 fixed-width ASCII instrument names.

Doom and Doom II ship *different* GENMIDI lumps, and Final Doom reuses the
Doom II set — so the same track can legitimately sound different depending on
which IWAD's GENMIDI is loaded. A correct engine loads GENMIDI from the
active WAD stack like any other lump, with PWAD override, rather than baking
one set in.

### 5.2 Two-operator FM in plain terms

An OPL voice is built from two **operators**. Each operator is a sine-family
oscillator with its own pitch multiplier and its own ADSR envelope:

- The **modulator** operator's output wiggles the phase of the **carrier**
  operator. The carrier is what you hear; the modulator decides how bright,
  nasal, metallic or hollow it is. More modulator level = more sideband
  harmonics = brighter, more aggressive timbre, and because the modulator has
  its own envelope, brightness can decay over the note even while loudness
  sustains — the single most important trick in FM instrument design.
- **Feedback** routes the modulator's output back into itself, adding
  sawtooth-like grit; high feedback is how two sine operators fake a distorted
  guitar or a buzzy bass.
- **Additive mode** (the connection bit) sums both operators audibly instead
  of modulating — useful for organ-like or bell-like patches where two plain
  tones beat against each other.
- **Frequency multiplier** sets each operator's ratio to the note pitch
  (½, 1–10, 12, 15). Integer ratios give harmonic, instrument-like spectra;
  non-integer relationships (via the carrier/modulator ratio) give bells,
  gongs and inharmonic percussion.
- **ADSR envelope per operator:** attack rate, decay rate, sustain level,
  release rate, each a 4-bit logarithmic value, plus a sustain on/off flag
  (percussive patches decay to silence even while the key is held; sustained
  patches hold at the sustain level until note-off, then release).
- **Waveforms:** OPL2 offers four per operator — sine, half-sine (negative
  half muted), absolute-sine (negative half inverted, doubling apparent
  frequency content), and pseudo-sawtooth (quarter-sine pulses with silent
  gaps). These cheap waveform mutilations are a large part of the OPL sound.
  OPL3 adds four more waveforms and four-operator modes, but stock GENMIDI
  instruments are designed for OPL2 and use none of them.
- **Key scaling:** envelope rate and output level can scale with pitch
  (KSR/KSL), so high notes decay faster and sit quieter, roughly as acoustic
  instruments behave.
- **Tremolo and vibrato** are global low-frequency oscillators that operators
  can opt into per-patch.
- **Rhythm mode** (six melodic voices plus five dedicated percussion voices)
  exists on the chip, but Doom's GENMIDI approach instead defines percussion
  as ordinary fixed-pitch melodic patches on the percussion channel — simpler
  and channel-count predictable.

Nine two-operator voices is a hard polyphony ceiling: a dense passage with
double-voice patches can exhaust channels quickly, and voice stealing (which
note dies when a tenth arrives) is audible in the classic recordings. A
software reimplementation may raise the ceiling — **assumed** extended-mode
behaviour — but a strict mode should at least offer the classic limit,
because composers wrote around it.

### 5.3 Clean-room OPL

**Verified (built):** UltraDooM contains a clean-room FM implementation and a
GENMIDI parser (M6 milestone), selectable against bank B, with the cosmetic
proof holding across the switch. **Assumed / approximated:** envelope rate
curves and key-scaling behaviour are behavioural approximations derived from
documentation; no silicon A/B comparison against a real YM3812/YMF262 has been
claimed or performed.

The clean-room rules for this component, stated plainly:

- Implement from documented behaviour: operator model, envelope stages,
  waveform definitions, register *meanings* as published in datasheets and
  format documentation.
- Do **not** copy emulator source code, lookup tables, or ROM-derived data
  from any existing OPL emulator. A sine is mathematics; a copied log-sine
  table is someone else's work product.
- Where documentation is silent (exact envelope step timing, DAC quirks,
  output scaling), approximate, label the approximation, and let listening
  tests — not borrowed code — close the gap.

### 5.4 The pluggable voice bank

The sequencer does not know what a "program 29" sounds like. It talks to a
`MusicVoiceBank`: an interface that receives note/controller events and
renders audio. **Verified (built):** two banks exist —

- **Bank B, the designed FM bank:** original FM patches designed for this
  engine (the "B architecture" decision: pluggable voices first, OPL later).
  It is the regression baseline: switching to OPL and back must leave bank B
  rendering bit-identical to before.
- **The GENMIDI/OPL bank:** patches come from the loaded `GENMIDI` lump,
  rendered by the clean-room FM core, for the classic AdLib/Sound Blaster
  colour.

The interface leaves room for future banks (sampled/wavetable, physical
modelling, per-chapter custom banks) without touching the sequencer, the
playsim, or saved games. Bank selection is a user setting and a cosmetic
choice; it is never recorded in a demo.

## 6. Which music plays where

### 6.1 Per-map and per-chapter assignment

In vanilla, music assignment is a table, not a map property: episode/map
number → `D_*` lump name, with separate entries for title, intermission,
finale and text screens. Doom's E1M1 plays `D_E1M1`; Doom II's MAP01 plays
`D_RUNNIN`; and so on, with tracks reused across maps in Doom II's 32-map
campaign.

> **Correction (16 Dec 2026):** Episode 4 (*Thy Flesh Consumed*) has no
> `D_E4Mx` tracks and does **not** reuse earlier tracks sequentially. Its
> music is a **shuffled reuse** of E1–E3 tracks **[verified — DOOM.WAD
> census]**: E4M1=`D_E3M4`, E4M2=`D_E3M2`, E4M3=`D_E3M3`, E4M4=`D_E1M5`,
> E4M5=`D_E2M7`, E4M6=`D_E2M4`, E4M7=`D_E2M6`, E4M8=`D_E2M5`,
> E4M9=`D_E1M9`. Any table or assumption of sequential E4 reuse
> (E4Mn → the nth earlier track) is wrong; UltraDooM's assignment table
> must carry this exact mapping.

UltraDooM's campaign is chaptered (see chapter 01), so assignment is
**per chapter** as well as per map: each chapter declares its map tracks,
boss track, secret-map track, intermission and title pieces, and — for the
dynamic system in §7–§8 — its ambience bed and intensity stems. The map's own
declared track always wins over the chapter default; the chapter default wins
over silence. **Assumed** precedence, consistent with how UMAPINFO-style
overrides layer over IWAD defaults.

### 6.2 MUSINFO and music-change specials

Two community standards let a map change music mid-level, and both are
cosmetic by construction:

- **MUSINFO** (originating in Risen3D, widely supported): a text lump mapping
  numbers 1–64 to music lump names per map. A **music-changer thing** placed
  in a sector (editor numbers 14100–14164, where 14100 means "back to the
  map default") triggers the corresponding track when the player enters that
  sector. A short delay (30 tics in the reference behaviour) prevents rapid
  flip-flopping when the player straddles a boundary. **Verified (built):**
  MUSINFO support landed in UltraDooM's M7 (Boom) milestone.
- **Music-change line specials** (ID24): crossing or using a linedef changes
  the track, with the lump name taken from the line's textures (front side /
  back side). Immediate, unlike MUSINFO's delay; a missing lump means no
  change. These belong to the ID24 compat level (chapter 08).

UMAPINFO (chapter 08) also carries a per-map music field, which is the
cleanest way for a modern PWAD to declare "this map plays this lump" without
relying on the vanilla table.

Rules that keep music changes safe: a music change never blocks, never
touches playsim state, never restarts the *same* track if it is already
playing (unless explicitly retriggered), and fades or cuts according to user
setting. A missing or corrupt music lump means silence for that slot, not a
crash.

## 7. Dynamic intensity engine (design)

**Status: design, not yet built.** This section records Glenn's design intent;
nothing here should be read as shipped behaviour.

### 7.1 Idea

Classic Doom music is a fixed loop: the same riff plays whether you are
exploring an empty corridor or fighting for your life. The dynamic intensity
engine makes the score breathe with the fight — ambience when alone, full
band when the room erupts — by crossfading and layering stems (§8, §9) under
the control of a single smoothed **intensity value** in [0, 1].

### 7.2 Inputs

Intensity is computed from read-only playsim observations, sampled per tic and
smoothed:

- **Awake monster count**, weighted by threat (a cyberdemon outweighs a
  zombieman) and discounted by distance — monsters awake three rooms away
  should not pin the score at maximum.
- **Recent damage**, both dealt and taken, over a rolling window of a few
  seconds. A firefight is intense even if the awake count is small.
- **Kill rate** over the same window: rapid kills mean a rampage; the score
  should reward it, then settle.
- **Boss / finale flags** from chapter data: a floor under intensity during
  set-piece fights, regardless of the other inputs.
- Optionally, player state (very low health raises tension rather than
  energy — a different musical gesture: thinner, not louder). **Assumed:**
  keep this subtle or omit it; punishing low health with musical chaos helps
  no one.

### 7.3 Shaping: hysteresis and musical time

Raw inputs are jittery; music must not be. Three shaping rules:

1. **Asymmetric smoothing.** Intensity rises fast (a second or two — the
   ambush should hit musically almost as it hits visually) and falls slowly
   (many seconds — the score exhales after a fight, it does not stop dead
   when the last imp dies).
2. **Hysteresis thresholds.** Layer changes use separate up/down thresholds
   with a minimum dwell time, so hovering near a boundary cannot flutter a
   stem in and out. Five discrete bands (0 = ambience only … 4 = full
   assault) with crossfades between adjacent bands is the working model.
3. **Musical quantisation.** Stem entries/exits and deck crossfades land on
   bar or loop boundaries of the sequenced score where possible, so layers
   arrive *in time*. Ambience, being non-metric, may crossfade freely.

### 7.4 Replay safety

The intensity engine is a pure function of observed state plus its own
cosmetic smoothing state. It consumes no playsim RNG, writes nothing back,
and is not recorded in demos or saves. Two playbacks of the same demo may
legitimately sound different if the user changed audio settings between them;
the *game* outcome is identical either way. That is the whole point of the
cosmetic rule (§11), and it is what makes an expressive system like this safe
to build on top of a determinism-obsessed engine (chapter 08).

## 8. Hodges ambience meets classic MIDI: the dual deck

**Status: Glenn's design idea; not yet built.** The ingredients, however, are
historical fact.

### 8.1 Two Dooms, two scores

The PC original's Bobby Prince score is sequenced heavy metal: riffs,
double-kick patterns, and synth leads, composed for General MIDI and heard by
most players through FM. The 1995 PlayStation conversion took the opposite
path: Aubrey Hodges replaced the score with dark ambient soundscapes —
droning, dissonant, reverberant textures sequenced on the PlayStation SPU for
levels, with Red Book CD audio for title, menus, intermission and finales —
and redesigned the sound effects to match. The same approach, deepened,
became the Doom 64 score. For a generation of players, "Doom music" means one
of these two things, and they barely resemble each other.

### 8.2 The mashup

Glenn's idea refuses to choose. Two decks run simultaneously:

- **Deck A — the world:** Hodges-style ambience. Drones, distant machinery,
  sub-bass dread. This is the sound of the place itself.
- **Deck B — the headphones:** the classic Prince score, sequenced live
  through the voice bank. The fiction: Doomguy is wearing headphones. The
  metal is *his*, diegetic in the most personal sense — the thing he plays to
  himself to keep moving.

The intensity engine (§7) is the crossfader. At rest, the world deck dominates
and the headphone deck is a faint bleed, as if leaking from earbuds at low
volume — low-passed, narrow, almost subliminal. As combat builds, the
headphones come up and open out (filter opens, stereo widens, level rises)
while the ambience thins to a bed underneath. At maximum intensity the
relationship inverts: full classic riff on top, ambience as sub-bass pressure
and reverb tail. When the fight ends, the headphones sink back and the place
reasserts itself. Equal-power crossfade curves keep the summed loudness
constant through the transition; the limiter (§10) catches the peaks where
both decks are loud at once.

Practical consequences, all **assumed** until built and heard:

- The two decks need not share tempo or key — ambience is non-metric — but
  the headphone deck's loop point and the ambience loop must both be seamless,
  or the crossfade will expose every seam.
- Ducking: a brief, gentle dip of both decks under very loud SFX (BFG, boss
  roar) keeps effects intelligible without pumping.
- The fiction gives the settings screen a natural language: "Headphones:
  off / bleed / full", "World ambience: off / on", "Intensity response:
  calm / standard / aggressive". A purist can pin either deck at 100% and get
  a straight classic or straight ambient game.

### 8.3 Rights note

Hodges' and Prince's recordings and compositions are their respective
rightsholders' property. The dual-deck design therefore ships as *machinery*:
the engine can crossfade an ambience deck against a sequenced deck, and
Glenn's personal build can bake in his own copies for private use, but no
commercial recording or composition is distributed with the engine. The same
rule governs stems (§9) and WADs generally: personal bake, never repo, never
public package.

## 9. Demucs stem pipeline

**Status: studio pipeline verified in Glenn's Demucs Studio; in-engine stem
playback is design.**

Demucs is a music source-separation model family: given a finished stereo
mix, it estimates the constituent **stems** — drums, bass, vocals, and
"other" in the standard four-stem model; an experimental six-stem model adds
guitar and piano. The estimates are reconstructions, not the original
multitracks: bleed between stems (cymbals ghosting in the vocal stem, bass
smearing into "other") is normal and must be listened for.

Glenn's Demucs Studio wraps this into a repeatable local pipeline: quality
presets (draft / standard / final / vocals / 6-stem), a per-run manifest,
and default-on analysis (tempo, key, loudness, waveform/spectrogram, lyric
transcription where vocals exist), with outputs archived to Drive in one
folder per track and verified before local copies are pruned. CPU separation
is slow — several times realtime on the studio VM — which is exactly why it
is an offline bake step, never an on-device feature.

For UltraDooM, stems are the raw material of the intensity engine:

1. **Separate** a track (Glenn's own productions, or material he has the
   rights to use personally) into stems.
2. **Analyse:** tempo, key, loudness per stem; find or set loop points on bar
   boundaries; trim to a clean loop.
3. **Assign roles:** ambience/other → world deck or low-intensity band;
   bass + drums → mid bands; guitar/lead/vocal → high bands. A stem that
   bleeds badly gets a narrower role or is dropped — the manifest records
   which model and preset produced it, so a better future separation can
   replace it cleanly.
4. **Normalise** stem loudness to a common reference so band crossfades are
   predictable, then let the mix bus and limiter (§10) do final control.
5. **Bake** the stem set into the personal build with its manifest; the
   engine only ever plays finished audio files and reads the manifest. No
   model runs on the phone.

The same pipeline serves the dual deck directly: a Hodges-style ambience
track needs no separation (it is already a bed), while a classic-style metal
track separated into drums/bass/other gives the headphone deck internal
intensity layers even before the crossfade to ambience begins.

## 10. Mix bus and the −1.5 dBTP limiter

**Verified (built):** the final mix passes a soft limiter with a ceiling of
**−1.5 dBTP** (decibels true peak). This is Glenn's standing media rule,
applied here to the game mix bus.

Why true peak, and why −1.5: sample-peak metering misses peaks that occur
*between* samples when audio is resampled or encoded — exactly what Android
audio paths, Bluetooth codecs and any downstream recording do. A true-peak
limiter oversamples the signal to estimate those inter-sample peaks and
holds them under the ceiling, leaving 1.5 dB of headroom for whatever the
output chain does next. The result is a mix that cannot clip downstream even
when a BFG shot, a boss roar, full-intensity stems and a door slam land on
the same sample.

Design points:

- **Soft knee, lookahead:** gain reduction eases in before the peak arrives,
  so limiting is inaudible as an event; it should only ever be heard as the
  *absence* of clipping.
- **SFX priority:** music/ambience duck slightly under loud effects rather
  than everything fighting the limiter equally. Intelligibility of gameplay
  audio outranks musical loudness.
- **Headroom staging:** individual layers are mixed conservatively so the
  limiter works only on genuine pile-ups, not continuously. A limiter that
  is always engaged is a volume knob with distortion.
- **Verification:** test signals (full-scale sine bursts, stacked SFX,
  worst-case stem pile-up) measured for true peak at the output.
  **Verified** at the JVM level in M5; **untested** through Android's audio
  stack, Bluetooth, and device speakers, which is where the ceiling earns
  its keep.

## 11. The cosmetic determinism rule

Everything in this chapter is governed by one rule, worth restating as the
chapter's closing law:

> **Audio is a pure observer.** Given the same playsim, audio may sound
> different (different bank, different settings, different device) — but the
> playsim must never sound different *because of* audio. No audio code path
> may consume playsim RNG, mutate thing/sector/player state, influence tic
> timing, or be required for a demo, save, or replay to reproduce.

Corollaries:

- **Proof obligation:** the engine carries a standing test — run a fixed
  replay with audio on and audio off (and across bank switches) and require
  identical playsim hashes. **Verified:** this proof held at M5 (audio on/off)
  and M6 (bank B vs OPL), and the E1M1 reference hash `5eefbb22` is the
  regression anchor (chapter 08).
- **Failure is silence, not a crash.** A missing lump, a corrupt MUS, an
  unavailable audio device: the game continues quietly. Audio must never be
  able to take the simulation down with it.
- **Settings are not state.** Volume, bank choice, headphone-deck balance and
  intensity response live in user settings, outside saves and demos.
- **Cosmetic randomness is quarantined.** Pitch detune, ambience variation
  and any generative element draw from a cosmetic RNG seeded independently of
  the playsim, so even their *sequence* cannot leak into gameplay.

This rule is what allows an engine that is simultaneously strict enough to
chase demo-sync (chapter 08) and free enough to crossfade Hodges against
Prince by kill-rate. Strictness lives in the playsim; expression lives in
the observer.

## 12. Open items

- **Untested:** Android compile, Android audio output latency/buffering,
  Bluetooth and speaker true-peak behaviour (no SDK on the build VM; laptop
  and device legs owed).
- **Assumed:** OPL envelope/key-scaling approximations vs real silicon; no
  A/B claimed. DMX velocity-clipping quirk handling per profile.
- **Design only:** dynamic intensity engine (§7), dual-deck crossfade (§8),
  in-engine stem playback (§9). Studio-side stem production is verified;
  engine-side consumption is not built.
- **Glenn's calls:** default bank (B vs OPL), default headphone/world balance,
  whether PC-speaker `DP*` sounds get a novelty mode, and final licensing of
  any baked music in personal builds.

## Sources

- MUS format — <https://doomwiki.org/w/index.php?title=MUS&mobileaction=toggle_view_mobile>
- DMX — <https://doomwiki.org/w/index.php?title=DMX&oldid=483061&mobileaction=toggle_view_mobile>
- GENMIDI — <http://doomwiki.org/wiki/GENMIDI>
- Sound lumps — <https://doomwiki.org/w/index.php?title=Sound&diff=cur&oldid=6045>
- Music — <https://www.doomwiki.net/w/index.php?title=Music&oldid=97924>
- MUSINFO — <https://doomwiki.org/wiki/MUSINFO>
- Yamaha OPL — <https://en.wikipedia.org/wiki/Yamaha_OPL>
- Doom (Sony PlayStation) — <https://doomwiki.org/w/index.php?title=Doom_(Sony_PlayStation)&mobileaction=toggle_view_mobile>
- Aubrey Hodges interview, Shacknews — <https://www.shacknews.com/article/117361/moving-forward-composer-aubrey-hodges-on-doom-64s-haunting-soundtrack>
- Aubrey Hodges interview, Laced Records — <https://www.lacedrecords.co/blogs/blog/doom-64-composer-aubrey-hodges-has-been-to-hell-and-back>
- Demucs — <https://pypi.org/project/demucs/4.0.0/>

*Project state (built milestones, test counts, PR pointers) is snapshotted in
[chapter 08](08-engine-and-d5-glossary.md). Audio milestones referenced here:
M5 sound+music, M6 OPL, M7 MUSINFO — see that chapter for heads and counts.*
