# UltraDooM Audio Inventory — Lane 4

**Date:** 16 Dec 2026 · **Scope:** names/sizes/catalog/design only. **No audio extracted.**
**Personal private build law:** official music/SFX and Aubrey Hodges material are
baked in on Glenn's laptop/private device only — never git, never public APK,
never BYO/import/SAF flow in the shipped personal build (campaign/music baked
at build time, straight to menu). This file is the catalog the bake is checked
against; it contains no lump payloads.
**Locked audio rules carried in:** dual deck (Hodges PSX ambience = world /
classic MIDI-OPL = headphone fiction), intensity-driven crossfade, Director
kept, true-peak ceiling **−1.5 dBTP**, HD/FHD default outside Classic/strict
(display only; audio identical across display modes), audio cosmetic /
replay-safe.

Sources read: `~/workspace/doom-encyclopedia/07-audio-and-music.md`,
`~/workspace/your_files/sovereign-doom-work-orders-dynamic-music-2026-12-15.md`
(WO-12..14), `ultradoom-wad-timeline-checklist-2026-12-16.md`,
`ultradoom-operations-hybrid-design-2026-12-16.md` (~30 Operations).

Labels: **verified** = measured here from a WAD directory on this VM;
**documented-convention** = naming/format stated in the encyclopedia or
checklist, not measured from an official WAD; **pending-inventory** = must be
censused on Glenn's laptop vault before bake. Nothing official is claimed
verified in this lane.

---

## 1. Freedoom audio lump census (verified)

Method: parsed only the WAD header + lump directory (name, size) of
`~/workspace/m12-work/freedoom/freedoom-0.13.0/freedoom1.wad` and
`freedoom2.wad`. No lump payload was read out or written anywhere.
Full per-lump list: `audio-lumps-freedoom.csv`
(`lump_name,size_bytes,category,source_wad`, 432 data rows).
Categories: `D_*` → music, `DS*` → sfx, `DP*` (PC-speaker set) + `GENMIDI` +
`DMXGUS`/`DMXGUSC` → other.

| Source WAD | Bytes | SHA-256 | Lumps total | Music `D_*` | SFX `DS*` | Other (`DP*`+GENMIDI+DMXGUS*) |
|---|---:|---|---:|---:|---:|---:|
| freedoom1.wad (IWAD) | 28,795,076 | `7323bcc168c5a45ff10749b339960e98314740a734c30d4b9f3337001f9e703d` | 3,163 | 41 · 1,537,905 B | 69 · 1,405,435 B | 69 · 22,295 B |
| freedoom2.wad (IWAD) | 28,787,748 | `a8772e088847032510d97ba2312406a6998f21cbab44d4ff10696faa9c0ecd4b` | 3,610 | 35 · 1,258,992 B | 109 · 2,501,567 B | 109 · 25,440 B |

No zero-size audio lumps, no duplicate audio lump names within either WAD.

### 1.1 Music lumps (verified names)

- **freedoom1 (41):** `D_E1M1`–`D_E1M9`, `D_E2M1`–`D_E2M9`, `D_E3M1`–`D_E3M9`,
  `D_E4M1`–`D_E4M9` (36 map tracks, one per episode map slot incl. secrets),
  plus `D_INTER`, `D_INTRO`, `D_INTROA`, `D_VICTOR`, `D_BUNNY`.
  Per-episode map-track bytes: E1 277,047 · E2 448,706 · E3 393,591 ·
  E4 320,116 (9 lumps each). Largest music lump `D_E4M5` 74,604 B;
  smallest 2,792 B. Note: several lumps exceed the 64 KiB MUS ceiling
  documented in encyclopedia §3, so format (MUS vs MIDI) per lump is
  **not** asserted here — directory parse cannot tell, and payloads were
  not inspected. Bake/engine must sniff format per lump, never assume.
- **freedoom2 (35):** `D_ADRIAN`, `D_AMPIE`, `D_BETWEE`, `D_COUNT2`,
  `D_COUNTD`, `D_DDTBL2`, `D_DDTBL3`, `D_DDTBLU`, `D_DEAD`, `D_DEAD2`,
  `D_DM2INT`, `D_DM2TTL`, `D_DOOM`, `D_DOOM2`, `D_EVIL`, `D_IN_CIT`,
  `D_MESSAG`, `D_MESSG2`, `D_OPENIN`, `D_READ_M`, `D_ROMER2`, `D_ROMERO`,
  `D_RUNNI2`, `D_RUNNIN`, `D_SHAWN`, `D_SHAWN2`, `D_SHAWN3`, `D_STALKS`,
  `D_STLKS2`, `D_STLKS3`, `D_TENSE`, `D_THEDA2`, `D_THEDA3`, `D_THE_DA`,
  `D_ULTIMA`.
  Largest `D_OPENIN` 83,172 B; smallest 2,705 B. Same format caveat.
  Per-map assignment (which track plays on MAP01..32, reuse pattern) is
  **not derivable from names alone** — it lives in the engine's assignment
  table / UMAPINFO, not the directory. Pending: derive from engine table
  when the Freedoom stand-in campaign is wired; do not guess reuse.

Per-episode mapping derivable from names: freedoom1 only, `D_E{e}M{m}` →
episode e, map m, 1:1, secrets included (`D_E1M9` etc.). Title/intermission/
finale slots by name: `D_INTRO`/`D_INTROA` (title), `D_INTER`
(intermission), `D_VICTOR`, `D_BUNNY` (finale) in freedoom1;
`D_DM2TTL` (title), `D_DM2INT` (intermission), `D_READ_M` (text/read-me
screen) in freedoom2 — name-derived, labelled as such.

### 1.2 SFX lumps (verified names; full list in CSV)

- **freedoom1: 69 `DS*`** (1,405,435 B; min 2,213 B, max `DSBRSSIT`
  110,488 B). **freedoom2: 109 `DS*`** (2,501,567 B; min 2,213 B, max
  `DSBOSSIT` 154,358 B). Every freedoom1 `DS*` name also exists in
  freedoom2 (69/69 overlap); freedoom2 adds 40, all Doom-II-roster/system
  sounds by name: boss/Icon (`DSBOSCUB`, `DSBOSDTH`, `DSBOSPIT`, `DSBOSPN`,
  `DSBOSSIT`), arachnotron (`DSBSPACT/DTH/SIT/WLK`), SSG (`DSDBCLS`,
  `DSDBLOAD`, `DSDBOPN`, `DSDSHTGN`), flame (`DSFLAME`, `DSFLAMST`),
  Keen (`DSKEENDT`, `DSKEENPN`), hell knight (`DSKNTDTH`, `DSKNTSIT`),
  mancubus (`DSMANATK/DTH/SIT`, `DSMNPAIN`), elemental (`DSPEDTH`,
  `DSPEPAIN`, `DSPESIT`), `DSRADIO`, revenant (`DSSKEACT/ATK/DTH/PCH/SIT/SWG`),
  `DSSSDTH`, `DSSSSIT`, arch-vile (`DSVILACT/ATK/DTH/SIT`, `DSVIPAIN`).
- Category shape by name suffix (both WADs): monster sight `*SIT*`, death
  `*DTH*`, active `*ACT*`, pain `*PAIN*`; weapons (`DSPISTOL`, `DSSHOTGN`,
  `DSPLASMA`, `DSBFG`, `DSRLAUNC`, `DSSAW*`, `DSPUNCH`, `DSCLAW`);
  world (`DSDOROPN/CLS`, `DSBDOPN/CLS`, `DSSWTCHN/X`, `DSSTNMOV`,
  `DSTELEPT`, `DSMETAL`, `DSSLOP`, `DSBAREXP`); player/UI (`DSPLPAIN`,
  `DSPLDETH`, `DSPDIEHI`, `DSOOF`, `DSNOWAY`, `DSITEMUP`, `DSWPNUP`,
  `DSGETPOW`, `DSITMBK`, `DSTINK`, `DSPSTART`, `DSPSTOP`, plus `DSJUMP`,
  `DSOUCH`).
- **`DP*` PC-speaker set:** 67 in freedoom1, 107 in freedoom2 — mirrors the
  `DS*` set minus `DSJUMP`/`DSOUCH` (no DP counterpart; consistent with
  those being non-vanilla additions). Tiny (5–279 B). Novelty-mode only;
  default off is a Glenn call already queued in encyclopedia §12.
- **`GENMIDI` 11,908 B in both WADs** (same size; bytes not compared —
  payload not read). Size matches the documented structure (8-byte
  `#OPL_II#` header + 175×36 B records + 175×32 B names = 11,908 B;
  arithmetic verified, content not).
- **`DMXGUS` (freedoom1) / `DMXGUSC` (freedoom2), 5,472 B each** —
  Gravis Ultrasound patch-mapping lump by naming convention
  (documented-convention; payload not inspected). Engine may ignore;
  catalogued so bake completeness checks don't flag it as missing/extra.

Sample rates / DMX header fields were **not** read (payload). Encyclopedia
§2 documents the convention (format 3, usually 11,025 Hz, occasionally
22,050 Hz, 8-bit unsigned mono, 32 pad bytes) — per-lump rate is a
laptop/bake-time measurement field (§4), not a directory fact.

---

## 2. Official catalog skeleton (documented-convention / pending-inventory)

**Official WADs on this VM: none found.** Bounded search 16 Dec 2026:
`find ~/workspace -maxdepth 2 -iname '*.wad'` → only
`tmp-m0/synthetic.wad` and `ultradoom-first-level/ud01-cold-open.wad`
(synthetic/original, not official); `m12-work`, `doom-encyclopedia`,
`ultradoom-wad-teardown` to depth 4 → only the two Freedoom IWADs.
(A deeper unbounded sweep was not run; workspace is huge and the checklist
already establishes official WADs live on Glenn's laptop/private vault.)
Therefore every official row below is pattern + pending-inventory. The only
official music lump names documented in the encyclopedia (§3, §6.1) are
`D_E1M1`, `D_RUNNIN`, `D_INTER`, `D_INTRO`, `D_VICTOR`, `D_BUNNY` — those
six are documented-convention; everything else is pattern only until the
laptop census (same directory-parse script, names/sizes only, hashes per
checklist §5) fills it in. Freedoom names in §1 must **not** be copied into
this table as official fact, however parallel the naming looks.

| Chapter (timeline order) | File(s) (checklist) | Music naming | SFX / other | Status |
|---|---|---|---|---|
| E1 Knee-Deep in the Dead | `DOOM.WAD` (Ultimate v1.9) | `D_E1M1` documented; pattern `D_E1M{m}` m=1..9 | `DS*` + `DP*` + `GENMIDI` (Doom set) by convention | pending-inventory |
| E2 The Shores of Hell | same IWAD | pattern `D_E2M{m}` | shared IWAD set | pending |
| E3 Inferno | same IWAD | pattern `D_E3M{m}` | shared | pending |
| E4 Thy Flesh Consumed | same IWAD (absent in registered/shareware — checklist trap) | pattern `D_E4M{m}`; reuse of earlier tracks possible, do not assume 9 unique | shared | pending |
| Title/intermission/finale (Doom I) | same IWAD | `D_INTRO`, `D_INTER`, `D_VICTOR`, `D_BUNNY` documented | — | documented-convention |
| E5 SIGIL | `SIGIL.WAD` PWAD on `DOOM.WAD`; optional `SIGIL_SHREDS.WAD` (Buckethead music add-on, separate file) | pattern unknown — PWAD may override `D_E5M{m}`-style or reuse Doom I slots; free vs paid builds differ in music (checklist) | inherits IWAD `DS*` unless overridden | pending; record which build + whether SHREDS present |
| E6 SIGIL II | `SIGIL2.WAD` / `SIGILII.WAD` | MIDI-soundtrack and MP3-soundtrack builds both exist (checklist) — lump format differs by build; pattern pending | inherits unless overridden | pending; record build type |
| Doom II | `DOOM2.WAD` v1.9 (BFG censored variant = different bytes) | `D_RUNNIN` documented (MAP01); pattern `D_<trackname>` ≤8 chars, tracks reused across 32 maps (encyclopedia §6.1) — full name list pending, do not transcribe from Freedoom | `DS*` superset (Doom II roster) + `DP*` + `GENMIDI` (**Doom II set differs from Doom I**, encyclopedia §5.1) | pending |
| No Rest for the Living | `NERVE.WAD` PWAD on `DOOM2.WAD` | pattern pending; may reuse Doom II tracks or carry own | inherits Doom II set unless overridden | pending |
| Plutonia | `PLUTONIA.WAD` (Final Doom) | pattern `D_<trackname>`; Final Doom reuses Doom II GENMIDI (encyclopedia §5.1); track list pending | `DS*`/`DP*`/`GENMIDI` by convention | pending; hash decides Plutonia vs TNT |
| TNT: Evilution | `TNT.WAD` (Final Doom) | same as Plutonia row | same | pending |
| Legacy of Rust (ID24) | file set: `ID1.WAD`, `ID1-RES.WAD`, `ID1-WEAP.WAD`, `ID24RES.WAD`, `ID1-MUS.WAD`, `ID1-TEX.WAD`, `IDDM1.WAD` (checklist) | music in dedicated `ID1-MUS.WAD` (newer KEX builds); lump names/format pending — ID24 era, may not be MUS at all | new-monster/weapon SFX expected in resource WADs; names pending | pending; partial set = incomplete chapter |
| Master Levels ×21 | 20 PWADs (`ATTACK.WAD` … `TTRAP.WAD`, `TEETH.WAD` = 2 levels) or combined `MASTERLEVELS.WAD` | pattern pending per file; likely inherit Doom II assignment by slot — do not assume | inherit Doom II set unless a PWAD overrides | pending; record form (20 files vs combined), never double-count |

### 2.1 Format notes (documented-convention, encyclopedia §2–§5)

- **SFX `DS*`:** DMX format 3, 8-bit unsigned mono PCM, usually 11,025 Hz
  (occasionally 22,050), header + 16 B pads each end that must be skipped.
  Positional model: distance attenuation, squared pan law, 8 classic
  channels, same-origin replacement, cosmetic-RNG pitch detune.
- **`DP*`:** PC-speaker tone sequences, assumed 140 Hz step; novelty only.
- **Music `D_*`:** MUS (DMX) — ≤64 KiB, ≤9 channels (8 melodic + 1
  percussion), 140 Hz tick, loop-by-restart, no loop marker. Standard MIDI
  also possible in later practice (SIGIL II MP3 build and Legacy
  `ID1-MUS.WAD` are the obvious non-MUS candidates — pending). Vanilla
  ≥1.5 converted MIDI→MUS at load, inheriting MUS limits; UltraDooM
  sequencer takes both front-ends into one event model (built, M5).
  Bake must record per-lump format sniff (MUS/MIDI/other) — never infer
  from size or name.
- **`GENMIDI`:** `#OPL_II#` + 175 instruments (128 GM + 47 percussion),
  two 16 B voices each, fixed-pitch/double-voice flags. Doom I ≠ Doom II
  set; Final Doom reuses Doom II's. Engine loads GENMIDI from the active
  WAD stack with PWAD override — so per-chapter bank identity is part of
  the bake manifest (§4), and switching chapter may legitimately change
  timbre of the same track. Bank B (designed FM) remains regression
  baseline; GENMIDI/OPL bank is the classic colour (built, M6; Android
  untested).
- **Assignment:** vanilla = table (episode/map → `D_*`), plus title/
  intermission/finale/text slots. UltraDooM layers per-chapter defaults
  under per-map declaration (map wins, chapter default next, silence
  last — assumed precedence). MUSINFO (14100–14164, 30-tic delay, built
  M7) and ID24 music-change lines (immediate) are the mid-map mechanisms;
  seam thresholds use the ID24 direction-aware repeatable form
  (operations design §3.2).

---

## 3. Dynamic deck mapping per Operation mood

Design sources: WO-12 (intensity), WO-13 (dual deck + headphone fiction),
WO-14 (stem/mashup pipeline), encyclopedia §7–§10, operations design §2
(30 Operations) + §3.2 (seam music). **Status: design, not built** —
intensity engine and dual-deck crossfade are unbuilt; sequencer, banks and
−1.5 dBTP limiter are built at JVM level, Android untested.

### 3.1 Global machinery (applies to every Operation)

- **Deck A — world/ambience:** Aubrey Hodges PSX-style bed (personal bake:
  Glenn's Hodges set, §5 call 1; public/original flavour: original dread
  compositions only). Non-metric, seamless loop, wide/reverberant.
  Dominates at rest; thins to sub-bass pressure + reverb tail at peak.
- **Deck B — headphones/classic:** the map's classic track sequenced live
  (MUS/MIDI → bank B or GENMIDI/OPL) or baked stem set (WO-14). At rest:
  faint low-passed narrow bleed. Combat: filter opens, stereo widens,
  level rises. Fiction settings language: Headphones off/bleed/full,
  World ambience off/on, Intensity calm/standard/aggressive; either deck
  pinnable at 100% (purist straight-classic or straight-ambient).
- **Intensity signal (WO-12, cosmetic-side only):** awake monster count
  (threat-weighted, distance-discounted), recent damage dealt + taken
  (rolling few-seconds window), kill rate (same window), boss/finale flag
  floor, optional low-health tension thinning (subtle or omitted —
  assumed). Smoothed 0.0–1.0; bands CALM <0.3, TENSE 0.3–0.65,
  HECTIC >0.65, BOSS override (WO-12); encyclopedia §7.3 five-band model
  (0 ambience-only … 4 full assault) is the finer-grained variant —
  reconcile band count at build, thresholds above are the WO starting
  values, all assumed/untested.
- **Hysteresis/shaping:** asymmetric smoothing (rise 1–2 s, fall many
  seconds), separate up/down thresholds + minimum dwell (no stem flutter),
  stem/deck changes quantised to bar/loop boundary of the sequenced deck
  where possible; ambience crossfades freely. Equal-power crossfade
  curves; hectic entry may punch in ~0.5 s (headphones slam on), calm
  return ~6 s (adrenaline drains) per WO-13; standard crossfade 2–6 s.
- **Seam-chamber ducking:** virtual seam (door/elevator/airlock/hell-gate)
  is an ambience-forward space — Deck B ducks to bleed (or out) during the
  ride, Deck A breathes, next mission's classic track punches back in at
  the far threshold via direction-aware ID24 music line (backtrack/respawn
  safe, operations §3.2/§3.3 audio score). Physical seams: same duck
  compressed to the threshold crossing; no track restart if the same track
  continues across the seam. Operation-boundary intermission airlock:
  intermission piece (`D_INTER`-slot) over ambience bed, stats/trophy card.
- **SFX ducking:** brief gentle dip of both decks under very loud SFX
  (BFG, boss roar); gameplay intelligibility outranks musical loudness.
- **−1.5 dBTP enforcement point:** single final stereo mix bus, after
  SFX + Deck A + Deck B (+ stems) sum, soft-knee lookahead true-peak
  limiter, ceiling −1.5 dBTP (locked). Layers gain-staged conservatively
  so limiter engages only on genuine pile-ups, never continuously.
  Verification: stacked-SFX/stem-pile-up test signals measured true-peak
  at output (JVM verified M5; Android/Bluetooth/speaker untested).
  Crossfades must not defeat it: equal-power curves + limiter catch the
  both-decks-loud midpoint.
- **Cosmetic-only / replay-safe rule (hard):** audio reads sim state,
  never writes it; intensity is a pure function of observed events + own
  cosmetic smoothing; no playsim RNG consumption (pitch detune/ambience
  variation from quarantined cosmetic RNG), nothing in saves/demos,
  settings are not state, missing/corrupt lump = silence not crash.
  Standing proof: fixed replay audio on/off + across bank switches →
  identical playsim hashes (held M5/M6, anchor `5eefbb22`). Director
  interaction: Director is kept and profile-gated/inert in strict;
  intensity may *observe* Director-spawned awake counts, Director must
  never read intensity/audio state back.

### 3.2 Per-Operation mood map (30 Operations, operations design §2)

Mood = bias on the global machinery: ambience character, classic-deck
posture, intensity floor/ceiling tendency. Per-map track identity still
comes from §2 assignment (pending official census); this table assigns
*roles*, not track names. All mood biases assumed/untested starting values.

| Op | Operation | Mood | Deck A (world) role | Deck B (headphones) role | Intensity bias |
|---|---|---|---|---|---|
| 1 | Phobos Incursion | techbase cold-start | low machinery drone, sparse | bleed→full fast; tutorial-readable | standard; CALM floor in E1M1 opening |
| 2 | Anomaly Crossing | corruption creep | drone gains dissonance at E2 | standard | TENSE floor from E2M1 |
| 3 | Tower and the Fall | boss→hell threshold | hell bed enters at E3 | boss floor at E2M8 | BOSS override E2M8 finale |
| 4 | Inferno | full hell | dominant dread bed | riff as defiance, late entry | high TENSE floor; BOSS E3M8 |
| 5 | Thy Flesh: Vengeance | vengeance, hardest Doom I | thin, hostile | aggressive response curve | HECTIC-leaning; fast rise |
| 6 | Baphomet's Interception | Satanic pocket | ritual drone, sub-bass | bleed longer, punch harder | slow rise, high ceiling |
| 7 | Perdition to Cursed Earth | descent | bed thickens per mission | standard-aggressive | TENSE floor throughout |
| 8 | Abyss of Despair | every map ≥1 Cyberdemon (SIGIL II) | pressure bed, never fully calm | near-pinned full in fights | HECTIC floor in combat; BOSS E6M8 |
| 9 | Earthfall: The Starport | Earth invasion, metal homecoming | city-ruin wind/machinery | classic-forward (`D_RUNNIN` slot opens campaign leg) | standard; Dead Simple arena surge |
| 10 | The Occupied City | urban grind | distant war bed | standard | standard |
| 11 | Strongholds and Secrets | secret detour (Wolfenstein/Grosse) | bed ducks for secret maps (novelty space) | secret-map track posture per assignment | CALM-leaning in secrets, spike on return |
| 12 | The Descent | chasm/nirvana unease | spacious, vertiginous reverb | thinner bleed, wider dynamic | slow fall (dread lingers) |
| 13 | Icon of Sin / Aftermath | finale→coda bridge | bed swells under Icon, drains into NRFTL | BOSS floor MAP30, then bleed | BOSS override, long calm tail |
| 14 | No Rest for the Living | earth coda, tomb dread | canyon/tomb bed | standard | TENSE floor hell-mountain leg |
| 15 | Plutonia: Gate Outpost | jungle-ruin ambush | humid ruin bed | aggressive (Plutonia density) | fast rise, HECTIC-leaning |
| 16 | The Hunted | hunted/speed pressure | sparse, exposed | pinned-leaning | high floor; relief windows short |
| 17 | Cyberden | secret cyber arena | bed out during Cyberden/Go 2 It | full, no bleed | BOSS floor in secrets |
| 18 | The Final Frontier | death-domain escalation | hell-industrial bed | aggressive | TENSE→HECTIC bias |
| 19 | Gateway of Hell | Plutonia finale | maximal dread bed | full in finale | BOSS override MAP30 |
| 20 | TNT: Io Station | station labs, difficulty dip authored | clean station hum (contrast after Plutonia) | standard, calmer curve honours the dip | standard-calm |
| 21 | Redemption | stronghold grind | industrial bed | standard | standard |
| 22 | Dead Zone | secrets + dead zone | bed thins in Pharaoh/Caribbean | secret posture per assignment | CALM secrets / spike return (as Op 11) |
| 23 | Lunar Mining Project | habitat/quarry dread | mining machinery bed | standard | TENSE floor Habitat onward |
| 24 | Last Call | river-styx finale | funereal bed | full finale | BOSS override MAP30 |
| 25 | The Vulcan Abyss | ID24 new-hell, ash/sanguine | new-ambience showcase (Legacy bed) | Legacy track posture (pending `ID1-MUS`) | standard; ambience-forward |
| 26 | Counterfeit Eden | false paradise | beautiful-wrong bed, major-key rot | bleed sweetened, then corrupted | slow rise, uncanny CALM |
| 27 | The Brink | campaign terminus | bed at maximum dread, then release | BOSS floor Brink finale | BOSS override; long exhale to credits |
| 28 | Master Trials I: Titan | anthology trial | host-chapter bed per branch | host track posture | standard; named-elite finale floor |
| 29 | Master Trials II: Circles | Dr. Sleep cantos, gothic | cathedral-hell bed | gothic-leaning bleed | TENSE floor |
| 30 | Master Trials III: Bad Dream | nested-secret terminus | dream-logic bed, unstable | unstable bleed→full in Bad Dream | erratic bias; BOSS floor Bad Dream |

Master branches in Campaign mode (hidden doors at locked hosts) inherit the
host Operation's mood row, not Ops 28–30, until entered as trials —
dual-door form itself is a queued Glenn call (operations §8.2).

---

## 4. Bake manifest fields needed from Glenn's inventory

Fail-closed personal bake: build refuses to bake if any recorded hash
mismatches (checklist §5). Hashes/names/sizes are safe to send to Phoenix;
**payloads stay laptop/private-vault only** — official WADs, Hodges tracks,
stem exports, and the baked pack never enter git, Drive-public, or a public
APK. Freedoom rows in §1 are the worked example of the census format.

### 4.1 Per-WAD record (every file in checklist §2–§3)

`filename_exact_case`, `byte_size`, `sha256`, `source`
(Steam/GOG/CD/Bethesda.net/Romero site/extract), `version_if_known`
(e.g. Ultimate v1.9, Doom II v1.9 vs BFG-censored, SIGIL free/paid,
SIGIL II MIDI/MP3 build, Legacy set completeness, Master form
20-files/combined), `chapter_assignment`, `lump_directory[]` =
{`lump_name`, `size_bytes`, `category` music/sfx/other} for `D_*`/`DS*`/
`DP*`/`GENMIDI`/`DMXGUS*` (directory parse only, same script as §1),
`genmidi_identity` (which chapter's set; size + sha256 of lump directory
entry — payload hash computed laptop-side, hash only crosses),
`music_assignment_table` (map slot → lump name, incl. title/intermission/
finale/text/secret slots, reuse explicit), `notes_traps` (censored,
missing yellow key TNT MAP31 variant, `bnetwads/` index name, etc.).

### 4.2 Per-music-lump / per-track record

`lump_name`, `source_wad` + `source_wad_sha256`, `size_bytes`,
`format_sniff` (MUS/MIDI/MP3/OGG/other — measured, never assumed),
`channels` + `duration_s` + `loop_behaviour` (restart/loop-points
`loop_start_s`/`loop_end_s` if baked audio), `bpm`/`key` if analysed,
`assigned_slots[]`, `deck_role` (classic/stem-bed/riff/full/intermission/
title), `bank_rendered_with` if pre-rendered (bank B / GENMIDI-OPL + which
GENMIDI set), `loudness` = {`integrated_lufs`, `true_peak_dbtp`,
`sample_peak_dbfs`} measured post-normalisation, `sample_rate_hz`,
`bit_depth`/`codec` for baked audio.

### 4.3 Per-SFX-lump record

`lump_name`, `source_wad_sha256`, `size_bytes`, `dmx_format` (expect 3),
`sample_rate_hz` (measured from header laptop-side; 11025/22050 expected),
`sample_count` (declared minus 32 pads), `category` (weapon/monster-sight/
pain/death/active/world/player/UI), `priority` + `same_origin_group` if
tuned, `loudness` = {`true_peak_dbtp`, `rms_dbfs`}. `DP*` set recorded as
present/absent + count only (novelty mode decision separate).

### 4.4 Hodges ambience set record (Deck A source)

`track_list[]` = {`title_or_id`, `source` (which release/rip Glenn owns —
PSX Doom / Final Doom PSX / Doom 64 / other; exact provenance is Glenn
call 1), `filename`, `sha256`, `byte_size`, `codec`, `sample_rate_hz`,
`channels`, `duration_s`, `loop_points`, `integrated_lufs`,
`true_peak_dbtp`, `assigned_operations[]`/mood tags, `redbook_or_spu`
(CD-audio title/menu/intermission pieces vs in-level SPU beds, per
encyclopedia §8.1)}. No Hodges audio crosses to this VM/repo; manifest
rows only.

### 4.5 Demucs stem layer record (WO-14)

Per stem set: `source_track_id` + `source_sha256`, `pipeline` =
{`tool` Demucs Studio, `model` (htdemucs 4-stem / 6-stem / RoFormer
vocals), `preset` draft/standard/final/vocals/6stem, `run_manifest_ref`},
`stems[]` = {`role` bed/bass/drums/riff/lead/vocal/other, `filename`,
`sha256`, `sample_rate_hz`, `duration_s`, `loop_start_s`/`loop_end_s`
(bar-aligned), `bpm`, `key`, `integrated_lufs`, `true_peak_dbtp`,
`bleed_notes` (cymbal ghosting, bass smear — role narrowed/dropped if
bad)}, `intensity_band_assignment` (which bands each stem enters),
`normalisation_reference_lufs`. Engine plays finished files + manifest
only; no model on phone. Studio outputs archive Drive `demucs/` per
standing rule, but official/Hodges-derived stems are personal-bake
material — private vault, not shared folders. Public/original flavour:
same pipeline on original/Freedoom material only, zero copyrighted audio,
scan + manifest proof (WO-14 acceptance).

### 4.6 What stays laptop-only (never crosses)

Official WAD files and any extracted lump payload; Hodges recordings;
Prince/SIGIL/Legacy music payloads in any format; Demucs stems derived
from copyrighted sources; the baked personal pack/APK. What may cross:
this catalog, hashes, sizes, lump names, assignment tables, loudness/
sample-rate measurements, mood/deck design, Freedoom census.

---

## 5. Glenn calls

1. **Hodges source set:** which exact set is Deck A — PSX Doom SPU beds,
   PSX Final Doom, Doom 64, Red Book CD pieces included or in-level beds
   only? Track list + provenance per §4.4. (Blocks bake manifest, not
   machinery.)
2. **Default deck per mode:** proposal on the table (WO §7.3, not locked)
   — Classic = classic-only (Deck B pinned, ambience off, Retro display),
   Arcade = dynamic dual-deck standard response, Power Fantasy = dynamic
   aggressive, headphones-forward. Confirm or flip per mode; also default
   bank B vs GENMIDI/OPL, and `DP*` novelty mode yes/no.
3. **Mashup vs crossfade default:** live dual-deck crossfade (WO-13,
   sequenced classic vs ambience bed) as default, with WO-14 pre-mashed
   stem sets as per-Operation special, or mashup-first where stems exist?
   Also band model: WO-12 three bands + BOSS vs encyclopedia five bands.
4. Secondary, queued elsewhere: Master dual-door (affects Op 28–30 mood
   inheritance), SIGIL SHREDS inclusion, SIGIL II MIDI vs MP3 build as
   bake source, Legacy `ID1-MUS` completeness.

---

## 6. Verification

- Freedoom census recomputed from directory parse; CSV row count 432 +
  header; counts/sizes in §1 cross-checked against CSV aggregates
  (music 41/35, sfx 69/109, other 69/109).
- Official WAD search bounded as stated in §2; absence claimed only
  within that bound.
- Deliverables contain names/sizes/hashes/design text only — no
  `.mus`/`.mp3`/`.ogg`/`.wav`/`.wad`/`.pdf` files, no extracted audio.
