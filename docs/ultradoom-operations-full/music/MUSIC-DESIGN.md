# UltraDooM — Dynamic Music Design

**Date:** 16 Dec 2026 · **Status:** complete design, not yet built.
**Glenn's brief (locked direction):** Aubrey Hodges ambience is the *normal*
music; classic metal arrives when waves hit hard; the fiction is Doomguy's
headphones switching on. The room is dread; the headphones are adrenaline.

**Sources:** `~/workspace/doom-encyclopedia/07-audio-and-music.md` (§§7–11),
`~/workspace/ultradoom-master-plan/07-dynamic-music-hodges.md` (squad E-audio /
WO-12…WO-14), `06-director-elites-roster.md` (director waves/elites),
`ultradoom-wad-teardown/squad/E-audio/E-AUDIO-REPORT.md` +
`deck-assignment-op1-5.csv` + `bake-manifest-fields.csv` (46 fields),
`05-campaign-chapters-master-levels.md` (chapter order, modes),
`vault-census-final/audio-catalog-final.csv` (classic `D_*` names),
`vault-census/psx-pk3-catalog.csv` (37 Hodges OGG names).
**Op1 source:** `~/workspace/your_files/ultradoom-operation1-complete-design-2026-12-16.md`
§§2/7/9/10.5 (squad E-audio consolidated there). Op1 locks incorporated:
Classic = classic music only, seam-chamber deck behaviour, no intermission
inside an Operation, community secret teleporter identity.

Claim labels: **verified** = checked in a source above · **assumed** = design
proposal in this doc, tune by ear · **untested** = needs laptop/device run.
**Names only:** this doc contains track *names* and metadata fields, never
audio payloads, never in git. Personal-bake provenance law (§13) governs all
Hodges/Prince material: Glenn's copies, private handoff, never repo/public.

Verified today (encyclopedia §1/§10/§11): MUS+MIDI sequencer, pluggable
`MusicVoiceBank` (designed FM bank B + clean-room GENMIDI/OPL), positional
SFX, −1.5 dBTP soft limiter, audio proven cosmetic (playsim hash identical
audio on/off and across bank switches; E1M1 anchor `5eefbb22`). The intensity
engine, dual deck, and stem playback below are **design only**.

---

## 1. The fiction, as engineering law

Two decks run simultaneously; intensity is the crossfader.

- **Deck A — the world (Hodges ambience).** Wide, low, reverberant,
  non-metric. This is the *normal* music: exploration, tension, aftermath.
  It never fully stops during play — it ducks and thins, because the place
  is still there outside the headphones.
- **Deck B — the headphones (classic Prince score).** Sequenced live through
  the voice bank (bank B default, OPL opt-in), stereo narrowed ~30% with
  presence EQ (assumed). At rest it is a faint low-passed bleed, as if
  leaking from earbuds; when a wave hits hard it punches in full and open.
- **Inversion at peak:** full classic riff on top, ambience reduced to
  sub-bass pressure + reverb tail. On the exhale, headphones sink, place
  reasserts. Equal-power curves keep summed loudness constant (§7).

Every parameter below serves one sentence: *ambience is where you are;
metal is what Doomguy plays to himself to keep moving.*

## 2. Intensity model

### 2.1 Inputs (read-only playsim observations, sampled per tic)

Intensity `I ∈ [0,1]` is computed cosmetic-side from recorded sim events and
state snapshots only. It never feeds back (§12).

| # | Input | Definition (assumed tuning) | Component |
|---|---|---|---|
| 1 | Awake threat | Σ over awake, player-targeting monsters of `threatWeight × distanceDiscount`. Threat ≈ director cost tier (fodder 0.03, rusher/skirmisher 0.05, gunner/artillery 0.07, tank/summoner 0.12, boss 0.30). Distance discount: 1.0 ≤512u, linear to 0.25 at 2048u, 0 beyond (awake three rooms away must not pin the score). | `A = min(0.45, Σ)` |
| 2 | Recent damage taken | HP lost in rolling 5 s window (armor-adjusted actual HP). | `T = min(0.25, hpLost5s × 0.005)` (50 HP/5 s saturates) |
| 3 | Recent damage dealt + kill rate | Damage dealt 5 s window scaled, plus kill-rate term: kills in 5 s, diminishing (`0.05,0.04,0.03,0.02,0.01…`). Rampage rewards, then settles. | `K = min(0.20, dealtTerm + killTerm)` |
| 4 | Director wave state | State machine input, §2.3: telegraph impulse, spawning/active floor, cleared exhale. | impulse/floor, §2.3 |
| 5 | Boss / elite | Boss or named elite awake+aware: floor 0.85. Promoted elite awake: floor 0.55. Multiple elites do not stack floors. | floor |
| 6 | Player health | **Tension axis, not energy** (§2.4). Low HP thins the mix; it does not add chaos. Small energy term only in Power Fantasy (desperation-as-fuel). | modifier |

Raw target: `I_raw = clamp(A + T + K + waveImpulse, 0, 1)`, then floors
applied: `I_target = max(I_raw, bossFloor, eliteFloor, waveFloor)`.
Exploration baseline: with no awake monsters and no recent damage,
`I_target` decays toward **0.10**, not 0 — the world deck breathes, it does
not flatline (silence is a designed state, §10, not the default).

### 2.2 Smoothing — asymmetric, musical

- Attack time-constant τ↑ ≈ **1.2 s** (ambush hits musically almost as it
  hits visually); release τ↓ ≈ **6 s** (score exhales, never stops dead when
  the last imp dies). Exponential smoothing per tic toward `I_target`,
  τ chosen by direction.
- **Impulse bypass:** director telegraph and boss-wake inject an impulse
  that raises smoothed `I` immediately to at least the TENSE threshold
  (telegraph) / BOSS floor (boss) — smoothing must not smear a set-piece.
- Smoothed `I` drives continuous parameters (deck gains, filter, width,
  §7.2); discrete band changes (§3) use hysteresis on smoothed `I`.

### 2.3 Director wave state (Continuous / NG+ only; director off elsewhere)

| Director state | Music behaviour |
|---|---|
| `IDLE` (no wave armed) | No contribution. |
| `TELEGRAPH` (fog/door cue, ≥1 s before monsters act) | **+0.20 impulse** + headphone click foley (§9.6) — the headphones hear Hell arrive *before* the wave lands. This is the signature moment; telegraph is authored ≥1 s (doc 06), so music can pre-punch. |
| `SPAWNING` / `ACTIVE` | Floor **0.65** while wave monsters alive and aware (HECTIC guaranteed for a real wave, even a small one); floor releases when ≤25% of wave HP remains. |
| `CLEARED` | Exhale event: release τ temporarily 3 s (faster drain — reward), no sting unless elite/boss died (§9). |
| `COOLDOWN` (director mercy/cooldown) | Cap `I_target ≤ 0.45` — mercy is silent in gameplay (doc 06) and must be silent here too: no musical tell that the director relented. Cap only prevents *new* HECTIC entry; never forces an audible drop mid-fight. |

In Classic/Power Fantasy (director off), authored ambushes still drive
inputs 1–3; only rows above are inert. Wave state is read, never written.

### 2.4 Health — the tension axis

Separate smoothed value `H ∈ [0,1]` from player HP (1 = critical):
`H = clamp((35 − hp)/35)` below 35 HP, 0 above; armor ≥50 halves it.
Effects (all subtle, all assumed): Deck B low-pass ceiling lowers
(§7.2 table ×(1−0.4H)), Deck A sub layer +2 dB, stem `full` layer capped
one band lower at H>0.7 (thinner, not louder — encyclopedia §7.2), optional
heartbeat only if Glenn enables it (default **off**; punishing low health
with musical chaos helps no one). Death is a hard state (§9.5), not H=1.

## 3. Bands, thresholds, hysteresis, cooldowns

Five discrete bands (encyclopedia §7.3) reconciled with master-plan states:

| Band | State | Enter (I ≥) | Exit (I <) | Deck picture |
|---|---|---|---|---|
| 0 | CALM-deep | — (I<0.18) | — | A full; B silent (not even bleed) |
| 1 | CALM | 0.18 | 0.12 | A full; B bleed −24 dB, low-passed 800 Hz |
| 2 | TENSE | 0.35 | 0.25 | A full; B riff stem −10 dB *or* A darkens/sub-pulse if no stems |
| 3 | HECTIC | 0.65 | 0.50 | B full; A ducked −12 dB bed |
| 4 | BOSS/ASSAULT | 0.85 or boss floor | 0.70 and no boss/elite floor | B full + boss/full stem; A sub+tail only |

**Hysteresis:** enter/exit gap ≥0.10 everywhere; band may move only one
step per evaluation except impulse bypass (telegraph→TENSE, boss→BOSS,
wave floor→HECTIC) and hard states (death/intermission/menu).
**Minimum dwell:** 4 s per band before a *downward* move; upward moves
dwell-free (combat does not wait). **Punch-in refractory:** after a HECTIC
exit, re-entry within 3 s requires I ≥0.75 (prevents door-straddle
flapping; MUSINFO's 30-tic anti-flip rule is the precedent, scaled up).
**Sting cooldown:** §9. **Track-change cooldown:** Deck A assignment changes
only at map/seam boundaries, never mid-map except MUSINFO/ID24 specials
(§6.3), which keep their reference delays.

### 3.1 Per-mode modifiers (assumed; Glenn call §15)

| Mode | Default music mode (§11) | Threshold shift | τ↑ / τ↓ | Notes |
|---|---|---|---|---|
| Classic | Classic-only (proposal) | n/a if classic-only; if Dynamic chosen: +0.05 all enters | 1.5 s / 7 s | Pistol-start authored balance; music must not editorialize. |
| Continuous | Dynamic | 0 (reference tuning) | 1.2 s / 6 s | Director wave rows live. The intended campaign sound. |
| Power Fantasy | Dynamic, aggressive | −0.10 enters, −0.05 exits | 0.8 s / 9 s | Parade stays a parade: metal arrives early, leaves late. Health adds +0.10 energy instead of thinning. |
| NG+ (Continuous base) | Dynamic | −0.05 enters | 1.0 s / 6 s | Matches director ×1.35 allowance; elites hold floors longer. |

### 3.2 Per-difficulty modifiers (skills 1–5; assumed)

Difficulty changes *how much fight there is*, so mostly the inputs already
scale. Small corrective shifts prevent saturation/starvation:

| Skill | Enter shift | Awake cap A | Rationale |
|---|---|---|---|
| 1 ITYTD | −0.08 | 0.45 | Few monsters; music still gets its moments. |
| 2 HNTR | −0.04 | 0.45 | |
| 3 HMP | 0 | 0.45 | Reference. |
| 4 UV | +0.03 | 0.50 | Denser maps; HECTIC must remain earned. |
| 5 Nightmare | +0.05 | 0.50, release τ↓ 8 s | Respawn pressure = sustained, not spiky. Boss floor unchanged. |

Shifts apply to band enters/exits equally (hysteresis gap preserved) and
clamp so BOSS enter ≤0.92. Difficulty/mode are read at map start and on
change; changing them mid-map re-derives thresholds without a band jump
(dwell resets, gains slew).

## 4. Era bands

Chapter order locked (doc 05): E1→E2→E3→E4→SIGIL→SIGIL II→Doom II→NRFTL→
Plutonia→TNT→Legacy of Rust; 21 Master branches host Doom II→TNT.
Music pools group into four era bands (director era-pool law, doc 06):

| Era | Chapters | Character |
|---|---|---|
| **I — Phobos/Hell** | E1, E2, E3, E4, SIGIL, SIGIL II | Doom I roster; Prince episode tracks + SIGIL E5/E6 sets |
| **II — Earth war** | Doom II, NRFTL, Master branches | Doom II named-track pool |
| **III — Final Doom** | Plutonia, TNT | Same named pool as II in catalog (verified: TNT/Plutonia WADs carry the identical `D_*` name set as DOOM2.WAD) — differentiation is by *assignment weighting*, not new names |
| **IV — Rust** | Legacy of Rust | id1.wad named pool |

Catalog gaps, stated plainly: `audio-catalog-final.csv` contains **no**
NRFTL (nerve) or Master Levels music rows and no separate TNT/Plutonia
compositions. NRFTL/Master maps therefore draw Deck B from the Era II pool
by assignment table until/unless a census adds names — never invent a lump
name. E4 has **no `D_E4Mx`** (verified correction, encyclopedia §6.1):
shuffled reuse E4M1=`D_E3M4`, E4M2=`D_E3M2`, E4M3=`D_E3M3`, E4M4=`D_E1M5`,
E4M5=`D_E2M7`, E4M6=`D_E2M4`, E4M7=`D_E2M6`, E4M8=`D_E2M5`, E4M9=`D_E1M9`.
Any sequential-E4 assumption is wrong and must not re-enter assignment data.

Operation-level bias, Ops 1–5 [assumed mood, squad E deck CSV, 36 rows]:
Op1 techbase cold-start, low machinery drone sparse, bleed→full fast
tutorial-readable, CALM floor E1M1, BOSS-leaning E1M5 · Op2 corruption
creep, drone gains dissonance at E2M1, TENSE floor from E2M1, BOSS floor
E2M4 finale · Op3 boss→hell threshold, hell bed enters E3M1, boss swell /
BOSS override E2M8 · Op4 full hell, dominant dread bed, riff as defiance
late entry, high TENSE floor, BOSS E3M8 · Op5 E4 vengeance, thin hostile
Hodges-forward bed masking shuffled track reuse, aggressive curve, bleed
lower than Op1 (reuse reads as callback), HECTIC-leaning, BOSS floor E4M6
finale (252 s `D_E2M4`, melodic-only). Secret maps throughout:
CALM-leaning bed, spike on return. Later Ops extend the same bias fields
(mood / Deck A role / Deck B posture / intensity bias / seam transition)
in campaign data — bias shifts floors/thresholds, never assignment canon.

Verified census facts the design must respect (squad E): DOOM.WAD audio
291 entries = 168 unique (123-entry duplicated E1 block, hash-identical —
bake deduplicates by name+hash, last-occurrence-wins recorded); 27 E1–E3
map lumps = 20 distinct compositions (hash pairs `D_E1M7`=`D_E2M5`,
`D_E1M8`=`D_E3M4`, `D_E2M9`=`D_E3M1`; near-identical variants keep
per-slot identity, never dedupe by ear); no-percussion tracks `D_E2M4`,
`D_E2M7`, `D_E3M7` (intensity/bleed must not key off drum presence);
controller-automation-heavy `D_E1M8`/`D_E3M4`, `D_E2M8`, `D_E1M2` (bake-by-
render must preserve controller curves or sequence live); MUS has no tempo
events — bar-quantisation (§7.1) uses duration+note-density metadata where
tempo is unknown, immediate punch otherwise.

## 5. Deck A assignment — Hodges ambience (37 names, verified census)

`psx-pk3-catalog.csv`, `psxtcmus.pk3/MUSIC/`: 20 level beds `D_PSX01–20`,
10 finale beds `D_FIN01–10`, 7 specials. Names only; assignment below is
**assumed** (no claim about original PSX map placement — Glenn's ears
reassign freely; the table is data, §13).

Specials (fixed roles):

| Name | Role |
|---|---|
| `D_TITLE.OGG` | Title/menu (Deck A only; §9.4) |
| `D_INTER.OGG` | Intermission bed under classic intermission track (§9.3) |
| `D_CRDTS.OGG` | Credits / campaign-complete |
| `D_PSEND1.OGG`, `D_PSEND2.OGG` | Episode/chapter ending text screens (alternate) |
| `D_CLUBD.OGG` | Secret-map / easter-egg bed (the joke stays a joke; §9.4) |
| `D_FINEND.OGG` | Final ending (post-Rust / campaign finale sting-bed) |

Level beds by era (rotation within era by map index; per-map override wins,
§6.3; no bed repeats on consecutive maps — rotation offset by chapter):

| Era | Beds | Finale/branch beds |
|---|---|---|
| I (E1–E3) | `D_PSX01–08` | `D_FIN01`, `D_FIN02` |
| I (E4, SIGIL I/II) | `D_PSX09–13` | `D_FIN03`, `D_FIN04` |
| II (Doom II, NRFTL, Masters) | `D_PSX14–18` | `D_FIN05`, `D_FIN06`; Master branches `D_FIN07` |
| III (Plutonia, TNT) | `D_PSX19`, `D_PSX20`, re-rotate `D_PSX03/07/11` (darkest-by-ear picks TBD) | `D_FIN08`, `D_FIN09` |
| IV (Rust) | re-rotate `D_PSX05/10/15/20` pending original Rust ambience | `D_FIN10`, `D_FINEND` |

Finale maps and named-elite maps use a `D_FIN*` bed from map start (the
place itself knows). Secret maps: era bed one rotation step darker +
`D_CLUBD` only where Glenn marks the map as the joke. Boss arenas: FIN bed
+ §9.2. All Deck A loops must be seamless (§7.4); a bed that cannot loop
cleanly gets rendered crossfade tails in the bake, recorded in manifest.

## 6. Deck B assignment — classic metal (names verified in catalog)

Deck B default = the map's own classic track (assignment table is canon;
dynamic system changes *level/filter/width*, not *which* track — the
headphones play what the map always played). Pools for fallback, branch,
and shuffle contexts:

- **Era I:** `D_E1M1–D_E1M9`, `D_E2M1–D_E2M9`, `D_E3M1–D_E3M9` (E4 per §4
  shuffled map, no exceptions), SIGIL `D_E5M1–D_E5M9`, SIGIL II
  `D_E6M1–D_E6M9`. Specials: `D_INTRO`, `D_INTROA`, `D_INTER`, `D_VICTOR`,
  `D_BUNNY`.
- **Era II/III:** `D_RUNNIN`, `D_RUNNI2`, `D_STALKS`, `D_STLKS2`, `D_STLKS3`,
  `D_COUNTD`, `D_COUNT2`, `D_BETWEE`, `D_DOOM`, `D_DOOM2`, `D_THE_DA`,
  `D_THEDA2`, `D_THEDA3`, `D_SHAWN`, `D_SHAWN2`, `D_SHAWN3`, `D_DDTBLU`,
  `D_DDTBL2`, `D_DDTBL3`, `D_IN_CIT`, `D_DEAD`, `D_DEAD2`, `D_ROMERO`,
  `D_ROMER2`, `D_MESSAG`, `D_MESSG2`, `D_AMPIE`, `D_ADRIAN`, `D_OPENIN`,
  `D_EVIL`, `D_ULTIMA`, `D_TENSE`. Specials: `D_DM2TTL`, `D_DM2INT`,
  `D_READ_M`. Era III weighting (assumed): Plutonia favours
  `D_EVIL/D_ULTIMA/D_COUNTD/D_DDTBLU`; TNT favours
  `D_MESSAG/D_IN_CIT/D_ADRIAN/D_OPENIN` — same names, different centre of
  gravity, so Final Doom does not sound like Doom II rerun.
- **Era IV (id1.wad):** `D_BILGE`, `D_BLANK`, `D_BONK`, `D_CLOUDY`,
  `D_DEJAVU`, `D_DISGUS`, `D_DRIVER`, `D_HELFOR`, `D_LAUGH`, `D_REGARD`,
  `D_SHORES`, `D_SKELET`, `D_TACTIC`, `D_VESPER`, `D_WELCOM`, `D_WIZARD`
  (+ shared `D_EVIL`, `D_DM2TTL`, `D_DM2INT`).

### 6.1 Precedence
Map-declared track (UMAPINFO/MUSINFO/ID24 special) > chapter assignment >
era pool rotation > silence. A missing/corrupt lump = silence for that slot,
never a crash (encyclopedia §11).

### 6.2 Boss/elite Deck B
Boss maps keep their authored track (E1M8=`D_E1M8` etc. — authored dread
outranks system). Named-elite fights do **not** swap track mid-map; they
raise floor + full stem (§7.3). Track swaps mid-fight read as bugs.

### 6.3 Mid-map changes
MUSINFO changer things (14100–14164, 30-tic delay, verified built M7) and
ID24 music-change line specials move Deck B assignment; Deck A bed follows
only if the changer targets a FIN/secret bed in campaign data. Never
restart the already-playing track unless explicitly retriggered; fade/cut
per §7.1. In Dynamic mode a changer also resets band dwell (new musical
idea, fresh hysteresis).

## 7. Crossfade, ducking, stems

### 7.1 Crossfade rules
- **Equal-power** curves everywhere; summed bus through −1.5 dBTP limiter
  (§12.2) so overlap cannot clip.
- **Punch-in (→HECTIC/BOSS):** 0.5–1.5 s (mode-scaled, §11), landing on the
  next bar line if ≤0.5 s away and MUS tempo known, else immediate.
  Optional original tape-click foley (§9.6), never a sampled recording.
- **Drain (→TENSE/CALM):** 4–8 s following release τ; riff dissolves into
  room tone. **TENSE entry:** 2–3 s blend, not a switch.
- **Deck A changes** (map/seam): 3–6 s crossfade under intermission/seam
  sting; ambience is non-metric, may crossfade freely, never hard-cut
  except death/menu hard states.
- Loudness pre-matched (§12.2) so fades are musical events, not volume
  jumps; acceptance cap: no perceived jump >2 dB (§14).

### 7.2 Continuous parameter map (smoothed I → mix, assumed)

| Parameter | I=0.1 CALM | I=0.35 TENSE | I=0.65 HECTIC | I=0.85+ BOSS |
|---|---|---|---|---|
| Deck A gain | 0 dB | −3 dB | −12 dB | −16 dB (sub+tail) |
| Deck A low-pass | open | open | 1.2 kHz | 600 Hz |
| Deck B gain | −24 dB (bleed) | −10 dB (riff) | 0 dB | 0 dB +full stem |
| Deck B low-pass | 800 Hz | 4 kHz | open | open |
| Deck B stereo width | 40% (earbud leak) | 70% | 100%* | 100%* |
| Reverb send A / B | long / none | long / short | tail / short | tail / short |

\*of the narrowed headphone image (§1); fiction-off setting = true 100%.
Interpolate smoothly between anchors; health axis (§2.4) multiplies Deck B
filter ceiling. Without stems, Deck B at TENSE is the sequenced track
itself at −10 dB/4 kHz — acceptable fallback, stems preferred (§7.3).

### 7.3 Stems (Demucs/RoFormer studio pipeline, encyclopedia §9)
Per-track stem set where Glenn bakes one: `bed` (ambience/other),
`riff` (classic entry layer), `full` (classic peak), optionally
`drums`/`bass`/`other` sub-stems. Roles by band: bed=0–2, riff=2,
drums+bass=3 entry, full/guitar/lead=3–4. Rules:
- Stems of one set are **sample-aligned, same loop length, bar-quantised**
  entry/exit; a stem that bleeds badly (cymbals in vocal, bass in other)
  gets a narrower role or is dropped — manifest records model+preset so a
  better separation replaces it cleanly.
- Stem loudness normalised to common reference before bake; engine gains
  are the §7.2 table, not per-stem improvisation.
- Sequenced Deck B and stem Deck B never play the same track simultaneously
  (double riff = chorus mush); stem set, where present, *replaces*
  sequencer for that map. Bank choice then applies to non-stem maps.
- No model runs on-device; engine plays finished files + manifest only.

### 7.4 Loops
Both decks seamless-loop or the crossfade exposes every seam. Loop points
sample-accurate via manifest (`loopStartMs/loopEndMs`); rendered crossfade
tails where a clean loop is impossible; MUS loops by restart (no loop
marker, encyclopedia §3) — sequencer must restart gaplessly, all-notes-off
at loop boundary, no hanging sustain.

### 7.5 Ducking (SFX intelligibility outranks musical loudness)
Sidechain-style gain dip on both decks, fast attack (5 ms), release
250–400 ms, no pumping (max one duck envelope, retrigger extends):
BFG fire / boss roar / named-elite death: **−4 dB**; rocket/BFG explosion,
player pain scream: **−2.5 dB**; secret/key sting: decks −3 dB under sting.
Ordinary SFX never duck. Ducking is cosmetic gain only.

## 8. Silence design

Silence is a composed state, not an absence of system. Rules:
- **True silence** (both decks −∞) only: pre-title beat, death cut (§9.5),
  boss-intro held breath (≤2.5 s, authored per finale, then punch-in),
  post-Icon/finale collapse before intermission, and player setting Off.
  Never as a bug fallback mid-map — missing asset = other deck carries.
- **Near-silence / room tone:** CALM-deep (band 0) after 45 s with zero
  awake monsters and zero damage: Deck A eases to −18 dB, Deck B bleed
  off. The place holds its breath; first sight sound re-enters TENSE via
  impulse. Cap: room tone never below −24 dB re reference (phone speakers
  must still read *something* is playing; total silence reads as crash).
- **Post-massacre hush:** wave/boss cleared with kill-rate spike: 1.5 s
  Deck B cut + Deck A tail only, then drain resumes — the exhale is
  audible because the metal *stopped*, not faded. Once per fight
  (cooldown 20 s), never in Power Fantasy (parade doesn't hush).
- **Secret hush:** entering secret sector: decks dip −6 dB for sting (§9.4).
- Accessibility: silence states never remove SFX; a "reduce dynamic range"
  setting (§11) floors Deck A at −12 dB and disables hush/room-tone.

## 9. Stingers and hard states

Stingers are one-shots over the current band; no band change unless stated.
Original foley/motifs only in any public flavour; personal bake may use
Glenn's studio material. Global sting cooldown 1.5 s, priority queue:
boss > death > secret > key > elite-kill > seam. A sting never ducks SFX.

### 9.1 Seam (intra-Operation, Operation boundary, chapter seam)
Op1 seam chambers (blast-door/elevator/drop-shaft between maps, physical
stitch or virtual; Op1 §2): **Deck B ducks to bleed, Deck A breathes**
(rises to full, filter opens), classic punches back in at the far threshold
via direction-aware ID24 music line; **no restart if the same lump
continues** across the seam. Single low seam motif (sub pulse + distant
metallic hit, original) at the threshold, intensity eases toward baseline
0.10, dwell reset. **No intermission inside an Operation** (Op1: seamless,
no menu) — intermission beat only at Operation boundary (e.g. E1M5→E1M6,
toll+checkpoint there) and chapter seams, where Deck A also crossfades
era bed→era bed (3–6 s). Toll/director-ledger events make **no** musical
tell (mercy silence, §2.3). Op1 shape [assumed mood, Team E]: E1M1 opening
CALM floor, standard curve, E1M9 CALM-leaning bed with spike on return,
E1M5 finale BOSS floor; classic durations D_E1M1 96 s, D_E1M2 155 s,
D_E1M3 272 s, D_E1M9 137 s, D_E1M4 171 s, D_E1M5 164 s [verified, Op1 §9].

### 9.2 Boss / named elite
Boss wake: impulse to BOSS band immediately (no dwell), FIN bed already
under (§5), optional ≤2.5 s held-breath silence only where authored.
Named-elite wake: floor 0.55 + elite motif (short, dry, headphone-side —
*he* noticed it). Boss death: full-stem cut on death tic, 1.5 s hush (§8),
then drain; elite death: sting + floor release after 4 s. No exit to CALM
mid-fight while any boss/elite floor holds.

### 9.3 Intermission / text / victory
Hard state: decks stop, intermission piece plays (classic `D_INTER` /
`D_DM2INT` over `D_INTER.OGG` bed at −14 dB in Dynamic; classic-only mode =
classic alone). Text screens: `D_PSEND1/2` alternate (Dynamic) /
`D_VICTOR`/`D_READ_M` (classic). Victory/finale: `D_FINEND.OGG` bed +
classic victory where authored. Intermission name-drops the named elite
(doc 05) — music does not sting the name; the text is the trophy.

### 9.4 Secret / key / community teleporter
Secret found: classic secret sting position + decks dip (§8), no sustained
change; `D_CLUBD` bed only on Glenn-marked joke maps. Key pickup: short
motif, cooldown-shared. **Community teleporter** (assumed = Master-branch
secret-exit teleporter / branch entry): teleport SFX leads, decks hush
−8 dB during transit, branch FIN bed (`D_FIN07`) fades in on arrival,
Deck B reassigns to branch track, intensity baseline reset — stepping
through should sound like leaving the war for somewhere older. Return
teleporter reverses with host-era bed. If "community teleporter" names a
different feature in Op docs, sting attaches to that threshold event.

### 9.5 Death / menu / title
Death: Deck B hard cut, Deck A tail rings 3 s into near-silence, no sting
mockery. Respawn/load: baseline CALM, beds re-fade 2 s. Menu/title:
`D_TITLE.OGG` (Dynamic/Ambience) or `D_INTRO`/`D_DM2TTL` (Classic-only);
attract/demo playback uses Dynamic defaults, cosmetic only.

### 9.6 Headphone click
Original foley (tape-start/click) on telegraph impulse and HECTIC punch-in
from CALM, max once per 10 s, −18 dB re Deck B. Toggleable; default on in
Dynamic (Glenn call §15 — characterful or gimmick).

## 10. Implementation shape (assumed)

Cosmetic-side `IntensityEngine` (pure function of event stream + smoothing
state, unit-testable without audio) → band state machine (§3) →
`DeckMixer` (gains/filter/width/ducking §7, equal-power, bar-quantised
where tempo known) → existing mix bus + limiter (§12.2). Deck A streams
from baked assets (no full decode in RAM); Deck B sequencer or stem files;
music/SFX buses keep separate buffer sizing so SFX latency never pays for
music. Audio focus/Bluetooth/interruption follow platform norms; latency
measured on Moto G (untested). Work orders WO-12 intensity, WO-13 dual
deck, WO-14 stems (doc 07) map 1:1 onto §§2–3, §§5–9, §7.3.

## 11. Settings, sliders, defaults per mode

| Setting | Options / range | Classic | Continuous | Power Fantasy |
|---|---|---|---|---|
| Music mode | Dynamic / Classic only / Ambience only / Off | **Classic only** (proposal) | **Dynamic** | **Dynamic** |
| Intensity response | Calm / Standard / Aggressive (scales enters ∓0.07, τ↑ ×1.4/1/0.7) | Standard | Standard | Aggressive |
| Headphone fiction | On/Off (narrowing, EQ, click) | On* | On | On |
| Crossfade length | Short/Standard/Long (×0.6/1/1.6 on §7.1) | Standard | Standard | Short |
| Music (Deck B) volume | 0–100 | 80 | 80 | 90 |
| Ambience (Deck A) volume | 0–100 | 80 | 80 | 70 |
| SFX volume | 0–100 | 100 | 100 | 100 |
| Classic voice bank | Designed FM (B) / OPL | Designed FM | Designed FM | Designed FM |
| Reduce dynamic range | On/Off (§8 floors) | Off | Off | Off |
| Low-health tension | On/Off (§2.4) | On | On | Off (energy instead) |

\*Inert while Classic-only. **Classic classic-only:** Op1 §7 locks Classic
shape as "classic music only" (director off, VANILLA_STRICT, original
placements) and Arcade/Continuous as dynamic-deck; Power Fantasy director
on/off is an open Glenn call. Proposal reconciling lock + player choice:
Classic *defaults and presents* Classic-only as its identity; a player may
still opt into Dynamic per-profile (cosmetic, §12.1) unless Glenn wants the
lock hard. Continuous/Power Fantasy default Dynamic either way. `VANILLA_STRICT` proof runs default Classic-only, but music
mode is cosmetic and must never affect hash/demo validity (§12).
Settings persist via DataStore path (doc 03); demo/save headers may record
music mode as cosmetic flag only.

## 12. Determinism and the −1.5 dBTP chain

### 12.1 Cosmetic-only, replay-safe (encyclopedia §11, verified pattern)
Audio is a pure observer: reads sim events/state, writes nothing, consumes
no playsim RNG (pitch detune/ambience variation use quarantined cosmetic
RNG), never influences tic timing, saves, or demos. Intensity is a pure
function of the sim event stream + cosmetic smoothing state, so a replay
reproduces the same CALM→HECTIC arc; different settings may sound different,
game outcome identical. Failure = silence for that slot, never a crash.
Standing proof: fixed replay, playsim hash identical across Dynamic /
Classic-only / Ambience-only / Off and across bank switches (M5/M6 pattern,
E1M1 anchor `5eefbb22`).

### 12.2 Gain staging and limiter (Glenn's −1.5 dBTP rule)
Chain: Deck A / Deck B (sequencer or stems) / stingers / SFX bus →
ducking (§7.5) → mix bus → **soft-knee lookahead true-peak limiter,
≥4× oversampled detection, ceiling −1.5 dBTP exactly** (changing it is a
Glenn call; gain-reduction budget occasional ≤2 dB, sustained GR =
staging bug [assumed, squad E]) (verified built, JVM level; Android/Bluetooth/speaker
untested) → output. Targets (assumed): Deck A −16 LUFS integrated,
Deck B −14 LUFS, stingers −16 LUFS short-term max, assets true-peak
≤−1.8 dBTP pre-mix so limiter works only on genuine pile-ups (BFG + roar +
full stems + door), never continuously — a limiter always engaged is a
volume knob with distortion. Oversampled true-peak estimation catches
inter-sample peaks from resampling/Bluetooth codecs; 1.5 dB headroom is
for whatever the output chain does next. SFX priority via ducking, not
limiter fighting. Verification: full-scale bursts + worst-case pile-up
measured at output (§14).

## 13. Bake manifest fields

Music never enters git; repo holds schema + engine. Personal bake asserts
provenance fail-closed (doc 02 validator): `personal-bake` assets rejected
by any non-personal build; public flavour = original/Freedoom only with
source logs; Sovereign Nodes inherits public rule, Hodges deck never
crosses. Per-asset manifest record (assumed schema, extends doc 07 §4.2):

```json
{ "id": "amb_era1_e1", "deck": "A|B|stemset|sting", "era": "I|II|III|IV",
  "chapter": "E1", "map": null, "name": "D_PSX01.OGG",
  "file": "music/<bake-path>", "format": "opus|ogg|mus|midi",
  "loopStartMs": 0, "loopEndMs": 0, "loopTailMs": 0,
  "bpm": null, "key": null,
  "lufsIntegrated": -16.0, "truePeakDb": -1.8, "gainDb": 0.0,
  "stems": { "bed": null, "riff": null, "full": null,
             "drums": null, "bass": null, "other": null },
  "stemModel": null, "stemPreset": null,
  "bandRole": "bed|riff|full|sting|special",
  "assignment": { "precedence": "map|chapter|era", "rotation": 0,
                  "finaleBed": false, "secretBed": false },
  "provenance": "personal-bake|original|freedoom",
  "sourceLog": null, "sha256": "<bake-time>", "bytes": 0 }
```

Canonical field list is squad E `bake-manifest-fields.csv` (46 fields:
wad/lump/music/sfx/bank/hodges_deckA/loudness/mix/provenance, each typed +
validation-ruled; DOOM.WAD rows fillable from census, Hodges rows wait on
Glenn's source set). The record above is the engine-facing subset.
Required: id, deck, era, name, file, loop points (or explicit no-loop),
lufsIntegrated, truePeakDb, provenance, sha256, bytes. Bake validator
reports pack size per asset class (assumed budget ≤120 MB music, Opus
64–96 kbps stereo loops 2–4 min, ~15–25 beds; doc 07 §3.3) and fails
closed on missing loudness/provenance/hash mismatch. Assignment tables
(§§5–6, incl. E4 shuffled map) are campaign data validated against catalog
names — an assignment naming a lump absent from census fails the bake.

## 14. Acceptance — listening tests

Scripted, recorded, measured; Glenn's ears are the final gate. Each test:
device (Moto G 2025 primary, BLU low-end secondary), output (speaker,
wired, Bluetooth), recorded output analysed for true peak + loudness.

1. **Arc test:** scripted sim event stream CALM→TENSE→HECTIC→BOSS→CALM;
   unit-test state machine (no audio) for hysteresis/dwell/refractory —
   zero flapping at thresholds, one-step moves, impulse bypass only where
   specified. Then live: E1M1 exploration→ambush→clear; punch-in ≤1.5 s,
   drain 4–8 s, no perceived jump >2 dB.
2. **Wave test (Continuous):** director telegraph → click + TENSE before
   spawn acts; ACTIVE floor holds HECTIC; CLEARED exhale; COOLDOWN mercy
   inaudible (blind A/B: listener cannot identify mercy windows).
3. **Boss/elite test:** wake = immediate BOSS, no CALM exit mid-fight,
   death hush once, floor release +4 s; elite motif audible, not annoying
   at 3× repetition.
4. **Seam/intermission/secret/teleporter:** §9.1/9.3/9.4 sequences end-to-
   end; beds crossfade without seam clicks; loop ≥10 cycles seamless per
   deck/stem set (one proof stem set first: E1M1 proposed).
5. **Silence test:** room-tone after 45 s idle (not read as crash on phone
   speaker), held-breath ≤2.5 s, post-massacre hush once, reduce-dynamic-
   range floors honoured.
6. **Pile-up / limiter:** BFG + boss roar + full stems + door slam stacked;
   recorded true peak ≤−1.5 dBTP on speaker/wired/Bluetooth; ducking
   audible as clarity, not pumping; limiter gain-reduction only on peaks.
7. **Mode/difficulty matrix:** Classic defaults classic-only; Continuous
   Dynamic reference; Power Fantasy early/late metal; skills 1/3/5 no
   saturation/starvation; mid-map setting change slews, never restarts.
8. **Cosmetic proof:** playsim hash identical across all music modes +
   bank switch + audio off (regression, §12.1); missing-asset slot =
   silence, no crash.
9. **Fatigue test:** 45-min Continuous session, Glenn ears: bleed not
   fatiguing, TENSE not spending HECTIC payoff, click foley characterful
   or cut. Any parameter failing twice gets retuned or removed, not
   defended.

## 15. Open Glenn calls

1. Classic classic-only (§11): Op1-locked shape — hard lock, or default-with-opt-in as proposed? Hodges source set (PSX Doom / PSX Final / Doom 64 / Red Book; candidate `psxtcmus.pk3` 37 OGGs) and mashup-vs-crossfade are also Glenn calls (Op1 §9); machinery unblocked.
2. Deck A era rotation (§5) by ear — especially Era III/IV re-rotations and
   which PSX beds are "darkest"; per-chapter vs per-map finale granularity.
3. Headphone click default on (§9.6); heartbeat default off (§2.4).
4. Mashup (WO-14 stems) vs live crossfade default; 3-band+BOSS vs 5-band
   (§3 adopts 5); Op5 reuse masking Hodges-forward vs classic-forward;
   bank B vs OPL default; `DP*` PC-speaker novelty mode default-off.
   First proof stem set (E1M1 proposed) and whether TENSE without stems
   (sequenced track at −10 dB) is acceptable ship fallback.
5. Community-teleporter hum level/discovery audibility (§9.4) — locked identity, tuning by ear.
6. Public-flavour ambience: original in-style composition (parked) —
   machinery here is flavour-agnostic by design.
