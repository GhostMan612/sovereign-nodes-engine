# Team E — Audio Lead Report (UltraDooM squad)

16 Dec 2026. Source: `~/workspace/wad-vault-local/DOOM.WAD` (Ultimate Doom
v1.9ud, 12,408,292 B, chmod 600, IWAD, 2,306 lumps, SHA-256
`6fdf3618…ce2e7f`). Builds on `../../audio/AUDIO-INVENTORY.md` (Freedoom
census + 30-Op deck design) and `../../op1/OP1-CENSUS.md`.

**Boundaries honored:** names/sizes/structure aggregates only. No music/SFX
payload extracted to docs/git; scripts parse directory + MUS event-type
aggregates + DMX headers in memory and emit counts/durations/hashes only.
Personal audio stays in `wad-vault-local` (600). Route B clean-room; D5/main
untouched; no execution-risk flag tripped. True-peak ceiling **−1.5 dBTP**
locked throughout.

## 1. Census headline numbers [verified]

| Set | Directory entries | Unique names | Unique bytes | Entry bytes (incl. duplicates) |
|---|---:|---:|---:|---:|
| Music `D_*` | 45 | 32 | 608,128 | 853,307 |
| SFX `DS*` | 122 | 67 | 687,489 | 1,222,616 |
| PC-speaker `DP*` | 122 | 67 | 4,114 | — |
| Bank `GENMIDI`+`DMXGUS` | 2 | 2 | 17,250 (11,908 + 5,342) | 17,250 |
| **Audio total** | **291** | **168** | — | — |

**Duplicate block (new finding, corrects prior phrasing):** 123 of the 291
entries are a physically duplicated E1-era audio block (55 `DS*` + 55 `DP*`
+ 13 `D_*`, directory indices 408–530 repeated at 531–653, different file
offsets). **All 123 duplicate pairs are hash-identical** [verified]. The 12
`DS*` singletons are the E2/E3 additions (`DSPLASMA`, `DSBFG`, `DSCACSIT`,
`DSCYBSIT`, `DSSPISIT`, `DSSKLATK`, `DSCACDTH`, `DSSKLDTH`, `DSCYBDTH`,
`DSSPIDTH`, `DSHOOF`, `DSMETAL`). Bake must deduplicate by name+hash (168
unique), never bake 291 payloads; engine lookup convention (last occurrence
wins) is recorded in the manifest spec. `DP*` mirrors `DS*` 67/67 — novelty
mode only, default-off is a Glenn call.

Files: `audio-entries.csv` (291 rows), `music-census.csv` (32),
`sfx-census.csv` (67), `sfx-category-map.csv`, `map-music-mapping.csv`
(36 maps + 5 slots), `deck-assignment-op1-5.csv` (36 rows),
`bake-manifest-fields.csv` (46 fields), `summary.json`,
`audio_census.py`, `make_deck_and_manifest.py`, `verify.py`.

## 2. Per-map music mapping E1–E4

E1–E3: `D_E{e}M{m}` 1:1 by lump name [directory-verified], 27 map lumps.
E1 unique 200,229 B · E2 170,825 B · E3 186,144 B. Non-map: `D_INTRO`
(1,485 B, title), `D_INTROA` (631 B, OPL/AdLib title variant), `D_INTER`
(29,082 B, intermission), `D_VICTOR` (13,752 B), `D_BUNNY` (5,980 B).

**E4 reuse — explicit, and a correction:** there are **no `D_E4M*` lumps**
[directory-verified] and E4 introduces no new tracks — but reuse is
**shuffled across E1/E2/E3, not sequential `E4Mx → D_E1Mx`** as
`op1/OP1-CENSUS.md` stated. Vanilla assignment table (cross-checked against
DoomWiki "Doom music" track listing, accessed 16 Dec 2026; blank MUS cells
read as "lump above"):

| Map | Lump | Map | Lump | Map | Lump |
|---|---|---|---|---|---|
| E4M1 Hell Beneath | `D_E3M4` | E4M4 Unruly Evil | `D_E1M5` | E4M7 And Hell Followed | `D_E2M6` |
| E4M2 Perfect Hatred | `D_E3M2` | E4M5 They Will Repent | `D_E2M7` | E4M8 Unto the Cruel | `D_E2M5` |
| E4M3 Sever the Wicked | `D_E3M3` | E4M6 Against Thee Wickedly | `D_E2M4` | E4M9 Fear | `D_E1M9` |

Only E4M4/E4M9 reuse E1 lumps. `D_E3M4` is hash-identical to `D_E1M8`, so
E4M1's lump-name choice matters only for PWAD-override semantics, not sound.
Bake manifest must carry this table verbatim; a sequential-E1 assumption
would play the wrong track on 7 of 9 E4 maps. **Parent/consolidation should
patch OP1-CENSUS + CONSOLIDATED-REPORT wording.**

**Distinct tracks:** 27 E1–E3 map lumps = 20 distinct compositions
(+title/victory/bunny = 23). Hash-identical cross-name pairs [verified]:
`D_E1M7`=`D_E2M5`, `D_E1M8`=`D_E3M4`, `D_E2M9`=`D_E3M1`. Near-identical
variants (same composition, different bytes — do not dedupe by ear):
`D_E1M6`/`D_E3M6`, `D_E1M7`/`D_E3M5`, `D_E1M9`/`D_E3M9`, `D_E2M7`/`D_E3M7`,
`D_INTER`/`D_E2M3`. Bake keeps per-slot lump identity; variant choice is
audible in at least the Waltz pair (bass volume) per DoomWiki notes.

## 3. MUS structure stats [verified, aggregate only]

All 32 unique music lumps sniff as MUS (`MUS\x1a`); every event walk reaches
score-end exactly at lump end (parser validation). MUS has **no tempo
events** — fixed 140 Hz tick, loop-by-restart, no loop marker; "tempo" for
the deck layer = duration + note density, both in `music-census.csv`.

- Duration: map tracks 84.0 s (`D_E1M6`/`D_E3M6`) – 272.0 s (`D_E1M3`);
  27 map lumps total 3,905.5 s; title stings 6.857 s each.
- Channels used per track: 3–12 incl. percussion ch15 (header primary
  channels 2–11, secondary 0 everywhere); instruments referenced 4–21.
- No percussion channel: `D_E2M4`, `D_E2M7`, `D_E3M7` — deck-B bleed on
  E2M4/E4M5/E4M6-family maps is melodic-only; intensity read must not key
  off drum presence.
- Totals: 201,406 events; 71,681 note-ons (= note-offs); 53,217 controller
  events; 4,795 pitch-wheel; 0 system events.
- Controller-automation-heavy tracks (volume/pan rides, sequencer must not
  flatten): `D_E1M8`/`D_E3M4` 16,035, `D_E2M8` 10,229, `D_E1M2` 6,774,
  `D_E2M2` 1,947 — these are also the largest lumps (59,535 / 46,022 /
  36,776 B). Bake-by-render must preserve controller curves or sequence live.
- Densest: `D_E3M3` 40.3 notes/s, `D_E3M8` 29.3, `D_E1M9` 27.7 — stem/
  crossfade quantisation to bar boundaries will feel busiest here.

## 4. SFX category map [verified headers; categories name-derived]

All 67 `DS*`: DMX format 3; 66 at 11,025 Hz, one at 22,050 Hz (`DSITMBK` —
resampler must not assume uniform rate); every lump satisfies
`size == 8 + declared_samples`, audible = declared − 32 pad bytes.
Total unique SFX duration 61.6 s; longest `DSSPIDTH` 3.07 s, shortest
`DSTINK` 0.015 s.

| Category | Lumps | Unique bytes | Duration | Subcategories |
|---|---:|---:|---:|---|
| weapon | 14 | 153,874 | 13.91 s | fire 6 · mechanism 4 · impact 4 |
| monster | 31 | 350,411 | 31.67 s | sight 10 · death 11 · active 3 · pain 2 · attack 3 · movement 2 |
| door | 4 | 36,106 | 3.26 s | `DSDOROPN/CLS`, `DSBDOPN/CLS` |
| pickup | 4 | 27,273 | 1.95 s | `DSITEMUP`, `DSGETPOW`, `DSITMBK`, `DSWPNUP` |
| world | 8 | 74,761 | 6.75 s | switch/platform 5 · teleport/explosion/gib 3 |
| player_ui | 6 | 45,064 | 4.07 s | pain/death/oof/noway/tink |
| **total** | **67** | **687,489** | **61.61 s** | |

Cross-name identical SFX: `DSOOF`=`DSNOWAY`=`DSSKLDTH` (3,918 B) [hash] —
three slots, one payload; manifest keeps slot identity. Monster set is
Doom-I roster only (no Doom II additions — those arrive with DOOM2.WAD).
Full per-lump table: `sfx-census.csv`; aggregates: `sfx-category-map.csv`.
Ambiguity flags: `DSTINK` filed player_ui (prior inventory agrees);
`DSHOOF`/`DSMETAL` filed monster-movement (prior inventory: world) —
category is a mix-priority hint only, Glenn/engine call if it ever drives
ducking.

## 5. Dynamic Hodges-vs-classic deck assignment, Op1–5

Machinery per `AUDIO-INVENTORY.md` §3.1 (Deck A Hodges world bed, Deck B
classic headphone bleed→full, intensity bands, hysteresis, seam ducking,
cosmetic/replay-safe). Per-map rows: `deck-assignment-op1-5.csv` (36 rows
incl. E4M7/E4M8 as Op6-part). Summary:

| Op | Maps (classic lumps) | Deck A (Hodges) | Deck B (classic) | Intensity bias |
|---|---|---|---|---|
| 1 Phobos Incursion | E1M1–3, E1M9*, E1M4–5 (`D_E1M1/2/3/9/4/5`) | low machinery drone, sparse | bleed→full fast, tutorial-readable | CALM floor E1M1; BOSS-leaning E1M5 finale |
| 2 Anomaly Crossing | E1M6–8, E2M1–4 | drone gains dissonance at E2M1 | standard | TENSE floor from E2M1 |
| 3 Tower and the Fall | E2M5, E2M9*, E2M6–8, E3M1–2 | hell bed enters E3M1 | standard, boss swell E2M8 | BOSS override E2M8 |
| 4 Inferno | E3M3–6, E3M9*, E3M7–8 | dominant dread bed | riff as defiance, late entry | high TENSE floor; BOSS E3M8 |
| 5 Thy Flesh: Vengeance | E4M1–2, E4M9*, E4M3–6 (reused `D_E3M4/E3M2/E1M9/E3M3/E1M5/E2M7/E2M4`) | thin hostile bed, **Hodges-forward to mask reuse** | aggressive curve, bleed lower than Op1 so reuse reads as callback | HECTIC-leaning, fast rise; finale E4M6 (252 s `D_E2M4`, melodic-only) |

Secret maps (E1M9/E2M9/E3M9/E4M9): CALM-leaning bed, spike on return.
Seams: Deck B ducks to bleed in seam chamber, Deck A breathes, classic
punches in at far threshold via direction-aware ID24 line; no restart when
the same lump continues (relevant E4M8 `D_E2M5` = E2M5's lump across ops).
All mood/bias values **assumed/untested** starting points; Hodges source set
is the blocking Glenn call (§7).

## 6. −1.5 dBTP chain spec (locked ceiling)

Signal order, single final stereo bus — nothing bypasses the limiter:

1. **Sources gain-staged conservatively:** Deck A bed, Deck B sequenced/
   baked classic, SFX positional mix each normalised to a recorded
   reference (LUFS for decks, peak/RMS for SFX) so the limiter engages
   only on genuine pile-ups, never continuously (gain-reduction budget:
   occasional ≤2 dB, sustained GR = staging bug, assumed threshold).
2. **Resampling:** SFX 11,025/22,050 Hz and sequencer output resampled to
   device rate (44.1/48 kHz) with clean interpolation; `DSITMBK` rate
   exception handled per-lump from manifest, never assumed.
3. **Crossfades equal-power** (both-decks-loud midpoint is the worst case
   the limiter must catch); hectic punch-in ~0.5 s, calm return ~6 s
   (assumed, WO-13). Seam + loud-SFX ducking applied **before** the bus.
4. **True-peak limiter:** soft-knee, lookahead, ≥4× oversampled true-peak
   detection, ceiling **−1.5 dBTP exactly** (locked; changing it is a
   Glenn call). Per-track baked material carries headroom so post-limiter
   measurement lands ≤ −1.5 dBTP with margin, not on the line.
5. **Verification (acceptance):** stacked-SFX pile-up (32 full-scale
   voices, the M5 JVM proof), both-decks-full crossfade midpoint, BFG +
   boss-roar duck recovery, and per-Op finale renders — all measured
   true-peak at output ≤ −1.5 dBTP. JVM-verified at M5; **Android/
   Bluetooth/speaker path untested** — device leg owed, no claim made.
6. **Replay safety:** audio reads sim state, never writes it; intensity
   and detune from quarantined cosmetic RNG; missing/corrupt lump =
   silence, not crash; audio on/off + bank switch ⇒ identical playsim hash.

## 7. Bake audio manifest fields

`bake-manifest-fields.csv`: 46 fields across wad / lump / music / sfx /
bank / hodges_deckA / loudness / mix / provenance, each with type,
required-ness, source, and validation rule. Fail-closed: any hash mismatch
refuses the bake; hashes/sizes/names cross to docs, payloads never do.
DOOM.WAD rows are already fillable from this census (32 music + 67 DS +
67 DP + GENMIDI/DMXGUS, E4 table §2); Hodges rows wait on Glenn's set.

## 8. Glenn calls

1. **Hodges source set** (PSX Doom / PSX Final / Doom 64 / Red Book incl.?)
   — blocks Deck A bake, not machinery. (Carried from AUDIO-INVENTORY §5.)
2. Default deck per mode (Classic classic-only / Arcade dynamic / Power
   Fantasy aggressive) + bank B vs GENMIDI/OPL default + `DP*` novelty.
3. Mashup (WO-14 stems) vs live crossfade default; 3-band+BOSS vs 5-band.
4. Op5 reuse masking: Hodges-forward + lower classic bleed (proposed §5)
   vs straight classic-forward callback.
5. Patch prior docs' sequential-E4 claim (OP1-CENSUS, CONSOLIDATED-REPORT)
   — parent/consolidation action, not done here (squad boundary).

## 9. Verification

`verify.py` (run output in handoff): forbidden-extension scan
(no `.mus/.mp3/.ogg/.wav/.wad` in this folder), CSV row counts, mapping
covers 36 maps + 5 slots with zero `D_E4*` lumps, deck covers 36 maps,
category counts sum to 67, entry multiset matches prior
`audio/audio-lumps-doom.csv`, summary.json sums recomputed from CSVs.
