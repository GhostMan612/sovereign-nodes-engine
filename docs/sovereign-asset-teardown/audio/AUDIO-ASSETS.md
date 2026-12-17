# Audio assets — aggregate teardown (metadata only)

Clean-room catalog of the private vault (`~/workspace/wad-vault-local/`): names, sizes, header fields, event counts, and header/tick-derived durations only. No samples, event streams, FM operator bytes, or OGG frames were extracted or written anywhere; the pk3 was stream-parsed in place. No OPL emulator source was consulted or reproduced. Regenerate with `catalog_audio.py`.

## Per-WAD summary

| WAD | type | bytes | lumps | MUS | MIDI | DS | DP | music B | SFX B | GENMIDI | DMXGUS |
|---|---|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|
| BETRAY.WAD | PWAD | 77,007 | 11 | 0 | 0 | 0 | 0 | 0 | 0 | — | — |
| DOOM.WAD | IWAD | 12,408,292 | 2,306 | 45 | 0 | 122 | 122 | 853,307 | 1,229,785 | 11908 | 5342 |
| DOOM2.WAD | IWAD | 14,599,800 | 2,919 | 35 | 0 | 107 | 107 | 938,835 | 1,249,967 | 11908 | 4876 |
| NERVE.WAD | PWAD | 3,819,855 | 108 | 0 | 0 | 0 | 0 | 0 | 0 | — | — |
| PLUTONIA.WAD | IWAD | 17,417,800 | 2,984 | 35 | 0 | 107 | 107 | 819,624 | 1,238,151 | 11908 | 4876 |
| SIGIL_II_V1_0.WAD | PWAD | 5,632,323 | 171 | 0 | 11 | 0 | 0 | 260,633 | 0 | — | — |
| SIGIL_v1_21.wad | PWAD | 4,640,210 | 146 | 0 | 11 | 0 | 0 | 256,104 | 0 | — | — |
| TNT.WAD | IWAD | 18,222,568 | 3,101 | 35 | 0 | 107 | 107 | 507,189 | 1,238,151 | 11908 | 4876 |
| TNT31.WAD | PWAD | 282,000 | 11 | 0 | 0 | 0 | 0 | 0 | 0 | — | — |
| id1-res.wad | PWAD | 18,263,585 | 2,206 | 0 | 0 | 38 | 0 | 0 | 643,977 | — | — |
| id1-weap.wad | PWAD | 123,775 | 6 | 0 | 0 | 0 | 0 | 0 | 0 | — | — |
| id1.wad | PWAD | 34,793,603 | 2,450 | 0 | 19 | 38 | 0 | 848,284 | 643,977 | — | — |

No audio lumps at all in: BETRAY.WAD, NERVE.WAD, TNT31.WAD, id1-weap.wad (map-only PWADs; they inherit IWAD audio).

## Music — DOOM.WAD ({'MUS': 45})

- size B: {'n': 45, 'min': 631, 'median': 17250, 'mean': 18962.38, 'max': 59535, 'total': 853307}
- duration s (est.): {'n': 45, 'min': 6.857, 'median': 150.857, 'mean': 136.98, 'max': 272.0, 'total': 6163.93}
- parse_ok: 45/45
- MUS primary channels (header): [(2, 2), (3, 4), (4, 1), (5, 6), (6, 7), (7, 8), (8, 7), (10, 7), (11, 3)]; secondary: [(0, 45)]; channels actually used: {'n': 45, 'min': 3, 'median': 8, 'mean': 7.76, 'max': 12, 'total': 349}
- MUS instruments/track: {'n': 45, 'min': 4, 'median': 13, 'mean': 13.09, 'max': 21, 'total': 589}; distinct instrument ids across WAD: 76 (ids ≥128 = percussion)
- MUS event totals: {'events_total': 282300, 'notes_on': 99364, 'notes_off': 99364, 'ev_pitch': 6572, 'ev_controller': 76955, 'ev_system': 0, 'volume_sets': 76484}
- MUS controllers used (id:count): {0: 349, 1: 2, 2: 3468, 3: 64613, 4: 8523} — 0=program,1=bank,2=modulation,3=volume,4=pan,5=expression,6=reverb,7=chorus,8=sustain,9=soft-pedal (DMX numbering)

## Music — DOOM2.WAD ({'MUS': 35})

- size B: {'n': 35, 'min': 3604, 'median': 21774, 'mean': 26823.86, 'max': 64808, 'total': 938835}
- duration s (est.): {'n': 35, 'min': 16.0, 'median': 264.0, 'mean': 261.84, 'max': 418.907, 'total': 9164.26}
- parse_ok: 35/35
- MUS primary channels (header): [(3, 1), (4, 2), (6, 6), (7, 10), (8, 8), (9, 1), (10, 1), (11, 4), (13, 2)]; secondary: [(0, 35)]; channels actually used: {'n': 35, 'min': 4, 'median': 8, 'mean': 8.66, 'max': 14, 'total': 303}
- MUS instruments/track: {'n': 35, 'min': 5, 'median': 20, 'mean': 18.37, 'max': 28, 'total': 643}; distinct instrument ids across WAD: 103 (ids ≥128 = percussion)
- MUS event totals: {'events_total': 318011, 'notes_on': 134374, 'notes_off': 134363, 'ev_pitch': 16808, 'ev_controller': 32431, 'ev_system': 0, 'volume_sets': 90728}
- MUS controllers used (id:count): {0: 432, 1: 6, 2: 5701, 3: 14030, 4: 12262} — 0=program,1=bank,2=modulation,3=volume,4=pan,5=expression,6=reverb,7=chorus,8=sustain,9=soft-pedal (DMX numbering)

## Music — PLUTONIA.WAD ({'MUS': 35})

- size B: {'n': 35, 'min': 3604, 'median': 18795, 'mean': 23417.83, 'max': 64808, 'total': 819624}
- duration s (est.): {'n': 35, 'min': 16.0, 'median': 152.0, 'mean': 165.54, 'max': 418.907, 'total': 5793.75}
- parse_ok: 35/35
- MUS primary channels (header): [(2, 1), (3, 5), (4, 3), (5, 2), (6, 5), (7, 9), (8, 6), (10, 3), (11, 1)]; secondary: [(0, 35)]; channels actually used: {'n': 35, 'min': 3, 'median': 8, 'mean': 7.29, 'max': 12, 'total': 255}
- MUS instruments/track: {'n': 35, 'min': 4, 'median': 14, 'mean': 14.17, 'max': 24, 'total': 496}; distinct instrument ids across WAD: 90 (ids ≥128 = percussion)
- MUS event totals: {'events_total': 270552, 'notes_on': 92477, 'notes_off': 92473, 'ev_pitch': 12296, 'ev_controller': 73271, 'ev_system': 0, 'volume_sets': 68064}
- MUS controllers used (id:count): {0: 303, 1: 1, 2: 3945, 3: 49561, 4: 19461} — 0=program,1=bank,2=modulation,3=volume,4=pan,5=expression,6=reverb,7=chorus,8=sustain,9=soft-pedal (DMX numbering)

## Music — SIGIL_II_V1_0.WAD ({'MIDI': 11})

- size B: {'n': 11, 'min': 5721, 'median': 22300, 'mean': 23693.91, 'max': 47266, 'total': 260633}
- duration s (est.): {'n': 11, 'min': 26.143, 'median': 141.6, 'mean': 134.47, 'max': 184.615, 'total': 1479.22}
- parse_ok: 11/11
- MIDI format/tracks/division: [((1, 11, 120), 1), ((1, 13, 120), 3), ((1, 14, 120), 1), ((1, 16, 120), 2), ((1, 17, 120), 1), ((1, 18, 120), 2), ((1, 19, 120), 1)]
- MIDI channels used: {'n': 11, 'min': 10, 'median': 13, 'mean': 13.45, 'max': 16, 'total': 148}; programs/track: {'n': 11, 'min': 8, 'median': 11, 'mean': 11.45, 'max': 14, 'total': 126}; distinct programs across WAD: 42
- MIDI note-ons total: 31,680; tempo events: 11

## Music — SIGIL_v1_21.wad ({'MIDI': 11})

- size B: {'n': 11, 'min': 4019, 'median': 24861, 'mean': 23282.18, 'max': 46072, 'total': 256104}
- duration s (est.): {'n': 11, 'min': 24.0, 'median': 169.412, 'mean': 179.95, 'max': 336.0, 'total': 1979.45}
- parse_ok: 11/11
- MIDI format/tracks/division: [((1, 9, 120), 1), ((1, 10, 120), 3), ((1, 11, 120), 1), ((1, 14, 120), 2), ((1, 15, 120), 3), ((1, 17, 120), 1)]
- MIDI channels used: {'n': 11, 'min': 7, 'median': 10, 'mean': 10.55, 'max': 15, 'total': 116}; programs/track: {'n': 11, 'min': 6, 'median': 9, 'mean': 9.91, 'max': 15, 'total': 109}; distinct programs across WAD: 48
- MIDI note-ons total: 39,041; tempo events: 11

## Music — TNT.WAD ({'MUS': 35})

- size B: {'n': 35, 'min': 358, 'median': 12972, 'mean': 14491.11, 'max': 64571, 'total': 507189}
- duration s (est.): {'n': 35, 'min': 4.8, 'median': 124.8, 'mean': 144.91, 'max': 300.629, 'total': 5071.99}
- parse_ok: 35/35
- MUS primary channels (header): [(2, 1), (3, 2), (4, 14), (6, 1), (7, 1), (8, 7), (9, 5), (11, 1), (13, 3)]; secondary: [(0, 35)]; channels actually used: {'n': 35, 'min': 2, 'median': 7, 'mean': 7.46, 'max': 14, 'total': 261}
- MUS instruments/track: {'n': 35, 'min': 2, 'median': 14, 'mean': 13.31, 'max': 24, 'total': 466}; distinct instrument ids across WAD: 85 (ids ≥128 = percussion)
- MUS event totals: {'events_total': 186160, 'notes_on': 83024, 'notes_off': 83024, 'ev_pitch': 5941, 'ev_controller': 14136, 'ev_system': 0, 'volume_sets': 31801}
- MUS controllers used (id:count): {0: 298, 1: 128, 2: 422, 3: 9143, 4: 4141, 7: 4} — 0=program,1=bank,2=modulation,3=volume,4=pan,5=expression,6=reverb,7=chorus,8=sustain,9=soft-pedal (DMX numbering)

## Music — id1.wad ({'MIDI': 19})

- size B: {'n': 19, 'min': 74, 'median': 49073, 'mean': 44646.53, 'max': 70626, 'total': 848284}
- duration s (est.): {'n': 19, 'min': 6.545, 'median': 179.077, 'mean': 168.5, 'max': 252.0, 'total': 3201.52}
- parse_ok: 19/19
- MIDI format/tracks/division: [((1, 2, 384), 1), ((1, 7, 384), 2), ((1, 10, 384), 1), ((1, 13, 384), 3), ((1, 14, 384), 3), ((1, 15, 384), 1), ((1, 16, 384), 3), ((1, 17, 384), 5)]
- MIDI channels used: {'n': 19, 'min': 1, 'median': 13, 'mean': 12.42, 'max': 16, 'total': 236}; programs/track: {'n': 19, 'min': 1, 'median': 11, 'mean': 10.63, 'max': 14, 'total': 202}; distinct programs across WAD: 48
- MIDI note-ons total: 131,927; tempo events: 40

## GENMIDI (OPL instrument bank)

- present in 4 WADs, 2 distinct bank(s) by SHA-256 (f5dbdc1f3064: DOOM.WAD; 0c595f1b0f51: DOOM2.WAD+PLUTONIA.WAD+TNT.WAD); sizes: [11908] B = 8-byte `#OPL_II#` header + 175×36 B records + 175×32 B names.
- instruments: 175 (128 melodic + 47 percussion); fixed-pitch: 46, double-voice: 1 (flags only — operator bytes deliberately not exported).
- full name list per WAD: `genmidi_instruments.csv` (e.g. #0 'Acoustic Grand Piano', #128 'Acoustic Bass Drum').
- DMXGUS (Gravis Ultrasound patch map, text INI): sizes/line counts in `wad_summary.csv`; content not reproduced.

## SFX — DS* (DMX digital) and DP* (PC speaker)

### DOOM.WAD
- DS: 122 lumps, 1,222,616 B; rates {11025: 120, 22050: 2}; header fmt {3: 122}; parse_ok 122/122
  - size B {'n': 122, 'min': 205, 'median': 10187.0, 'mean': 10021.44, 'max': 33880, 'total': 1222616}
  - duration s {'n': 122, 'min': 0.0179, 'median': 0.88595, 'mean': 0.9, 'max': 3.0723, 'total': 109.79} (sample_count/rate; count includes 16-sample pad at each end — trimmed durations in CSV)
  - longest: DSSPIDTH 3.0723 s @ 11025 Hz
- DP: 122 lumps, 7,169 B; parse_ok 122/122; tone steps {'n': 122, 'min': 7, 'median': 52.0, 'mean': 54.76, 'max': 182, 'total': 6681}; duration s @140 Hz {'n': 122, 'min': 0.05, 'median': 0.37145, 'mean': 0.39, 'max': 1.3, 'total': 47.72}; silent steps total 960

### DOOM2.WAD
- DS: 107 lumps, 1,244,557 B; rates {11025: 103, 22050: 4}; header fmt {3: 107}; parse_ok 107/107
  - size B {'n': 107, 'min': 205, 'median': 10843, 'mean': 11631.37, 'max': 57072, 'total': 1244557}
  - duration s {'n': 107, 'min': 0.0179, 'median': 0.9792, 'mean': 1.04, 'max': 5.1759, 'total': 111.74} (sample_count/rate; count includes 16-sample pad at each end — trimmed durations in CSV)
  - longest: DSBOSSIT 5.1759 s @ 11025 Hz
- DP: 107 lumps, 5,410 B; parse_ok 107/107; tone steps {'n': 107, 'min': 4, 'median': 47, 'mean': 46.56, 'max': 182, 'total': 4982}; duration s @140 Hz {'n': 107, 'min': 0.0286, 'median': 0.3357, 'mean': 0.33, 'max': 1.3, 'total': 35.59}; silent steps total 832

### PLUTONIA.WAD
- DS: 107 lumps, 1,232,741 B; rates {11025: 107}; header fmt {3: 107}; parse_ok 107/107
  - size B {'n': 107, 'min': 205, 'median': 10804, 'mean': 11520.94, 'max': 57072, 'total': 1232741}
  - duration s {'n': 107, 'min': 0.0179, 'median': 0.9792, 'mean': 1.04, 'max': 5.1759, 'total': 111.74} (sample_count/rate; count includes 16-sample pad at each end — trimmed durations in CSV)
  - longest: DSBOSSIT 5.1759 s @ 11025 Hz
- DP: 107 lumps, 5,410 B; parse_ok 107/107; tone steps {'n': 107, 'min': 4, 'median': 47, 'mean': 46.56, 'max': 182, 'total': 4982}; duration s @140 Hz {'n': 107, 'min': 0.0286, 'median': 0.3357, 'mean': 0.33, 'max': 1.3, 'total': 35.59}; silent steps total 832

### TNT.WAD
- DS: 107 lumps, 1,232,741 B; rates {11025: 107}; header fmt {3: 107}; parse_ok 107/107
  - size B {'n': 107, 'min': 205, 'median': 10804, 'mean': 11520.94, 'max': 57072, 'total': 1232741}
  - duration s {'n': 107, 'min': 0.0179, 'median': 0.9792, 'mean': 1.04, 'max': 5.1759, 'total': 111.74} (sample_count/rate; count includes 16-sample pad at each end — trimmed durations in CSV)
  - longest: DSBOSSIT 5.1759 s @ 11025 Hz
- DP: 107 lumps, 5,410 B; parse_ok 107/107; tone steps {'n': 107, 'min': 4, 'median': 47, 'mean': 46.56, 'max': 182, 'total': 4982}; duration s @140 Hz {'n': 107, 'min': 0.0286, 'median': 0.3357, 'mean': 0.33, 'max': 1.3, 'total': 35.59}; silent steps total 832

### id1-res.wad
- DS: 38 lumps, 643,977 B; rates {11025: 37, 12025: 1}; header fmt {3: 38}; parse_ok 38/38
  - size B {'n': 38, 'min': 2247, 'median': 13469.5, 'mean': 16946.76, 'max': 77215, 'total': 643977}
  - duration s {'n': 38, 'min': 0.2031, 'median': 1.221, 'mean': 1.53, 'max': 7.0029, 'total': 58.17} (sample_count/rate; count includes 16-sample pad at each end — trimmed durations in CSV)
  - longest: DSGATOPN 7.0029 s @ 11025 Hz

### id1.wad
- DS: 38 lumps, 643,977 B; rates {11025: 37, 12025: 1}; header fmt {3: 38}; parse_ok 38/38
  - size B {'n': 38, 'min': 2247, 'median': 13469.5, 'mean': 16946.76, 'max': 77215, 'total': 643977}
  - duration s {'n': 38, 'min': 0.2031, 'median': 1.221, 'mean': 1.53, 'max': 7.0029, 'total': 58.17} (sample_count/rate; count includes 16-sample pad at each end — trimmed durations in CSV)
  - longest: DSGATOPN 7.0029 s @ 11025 Hz

## Cross-WAD duplication (same lump name + SHA-256)

- DOOM.WAD directory lists 68 D_/DS lump names twice with identical payloads (per-WAD counts above include the duplicates; e.g. DOOM.WAD carries the Episode-1 set twice)
- 66 identical D_/DS lumps shared by DOOM.WAD + DOOM2.WAD + PLUTONIA.WAD + TNT.WAD
- 38 identical D_/DS lumps shared by DOOM2.WAD + PLUTONIA.WAD + TNT.WAD
- 38 identical D_/DS lumps shared by id1-res.wad + id1.wad
- 8 identical D_/DS lumps shared by DOOM2.WAD + PLUTONIA.WAD
- 4 identical D_/DS lumps shared by PLUTONIA.WAD + TNT.WAD
- 1 identical D_/DS lumps shared by DOOM.WAD + DOOM2.WAD

## psxtcmus.pk3 — Hodges PSX/Final Doom OGG catalog

- 38 entries: 37 OGG/Vorbis + 1 WAV; total 80,854,573 B uncompressed, 80,243,504 B in-container (Counter({'deflate': 38})).
- channels {2: 37}, sample rates {44100: 37}, nominal bitrate bps {64001: 26, 64000: 10, 80000: 1}
- duration s {'n': 37, 'min': 55.902, 'median': 308.767, 'mean': 333.78, 'max': 643.959, 'total': 12349.86} (last Ogg granule / sample rate)
- size B {'n': 37, 'min': 409953, 'median': 2020122, 'mean': 2184421.43, 'max': 4240776, 'total': 80823593}
- avg bitrate kbps {'n': 37, 'min': 38.8, 'median': 52.8, 'mean': 53.48, 'max': 70.6, 'total': 1978.6}
- vendors {'Xiph.Org libVorbis I 20030909': 26, 'Xiph.Org libVorbis I 20101101 (Schaufenugget)': 10, 'Xiph.Org libVorbis I 20040629': 1}
- spot-check (16 Dec 2026): granule durations match an in-memory ffmpeg decode-to-null for D_TITLE (191.32 s) and D_FIN05 (643.95 s); nothing was written to disk for the check.
- comment tags present on 1/37 tracks; example: MUSIC/D_FINEND.OGG → ENCODER=Cool Edit

| entry | bytes | duration s | ch | Hz | nominal kbps | avg kbps |
|---|--:|--:|--:|--:|--:|--:|
| MUSIC/DSBAREXP.WAV | 30,980 | 2.804 | 1 | 11025 |  | 88.4 |
| MUSIC/D_CLUBD.OGG | 1,086,250 | 130.09 | 2 | 44100 | 64 | 66.8 |
| MUSIC/D_CRDTS.OGG | 1,896,694 | 238.106 | 2 | 44100 | 64 | 63.7 |
| MUSIC/D_PSEND1.OGG | 409,953 | 55.902 | 2 | 44100 | 64 | 58.7 |
| MUSIC/D_PSEND2.OGG | 1,718,889 | 227.997 | 2 | 44100 | 64 | 60.3 |
| MUSIC/D_INTER.OGG | 1,631,251 | 208.222 | 2 | 44100 | 64 | 62.7 |
| MUSIC/D_PSX01.OGG | 3,065,730 | 490.998 | 2 | 44100 | 64 | 50.0 |
| MUSIC/D_PSX02.OGG | 2,006,158 | 299.677 | 2 | 44100 | 64 | 53.6 |
| MUSIC/D_PSX03.OGG | 2,788,249 | 432.3 | 2 | 44100 | 64 | 51.6 |
| MUSIC/D_PSX04.OGG | 3,711,019 | 552.15 | 2 | 44100 | 64 | 53.8 |
| MUSIC/D_PSX05.OGG | 1,446,665 | 211.958 | 2 | 44100 | 64 | 54.6 |
| MUSIC/D_PSX06.OGG | 1,887,316 | 281.13 | 2 | 44100 | 64 | 53.7 |
| MUSIC/D_PSX07.OGG | 2,143,312 | 327.445 | 2 | 44100 | 64 | 52.4 |
| MUSIC/D_PSX08.OGG | 3,239,786 | 460.565 | 2 | 44100 | 64 | 56.3 |
| MUSIC/D_PSX09.OGG | 2,938,787 | 418.508 | 2 | 44100 | 64 | 56.2 |
| MUSIC/D_PSX10.OGG | 2,085,996 | 301.584 | 2 | 44100 | 64 | 55.3 |
| MUSIC/D_PSX11.OGG | 2,273,119 | 338.86 | 2 | 44100 | 64 | 53.7 |
| MUSIC/D_PSX12.OGG | 1,889,852 | 300.774 | 2 | 44100 | 64 | 50.3 |
| MUSIC/D_PSX13.OGG | 2,076,712 | 308.767 | 2 | 44100 | 64 | 53.8 |
| MUSIC/D_PSX14.OGG | 1,737,936 | 269.375 | 2 | 44100 | 64 | 51.6 |
| MUSIC/D_PSX15.OGG | 2,456,665 | 372.454 | 2 | 44100 | 64 | 52.8 |
| MUSIC/D_PSX16.OGG | 1,635,510 | 255.739 | 2 | 44100 | 64 | 51.2 |
| MUSIC/D_PSX17.OGG | 2,040,315 | 314.984 | 2 | 44100 | 64 | 51.8 |
| MUSIC/D_PSX18.OGG | 2,068,385 | 321.776 | 2 | 44100 | 64 | 51.4 |
| MUSIC/D_PSX19.OGG | 1,970,642 | 298.658 | 2 | 44100 | 64 | 52.8 |
| MUSIC/D_PSX20.OGG | 3,586,649 | 497.607 | 2 | 44100 | 64 | 57.7 |
| MUSIC/D_TITLE.OGG | 1,429,357 | 191.321 | 2 | 44100 | 64 | 59.8 |
| MUSIC/D_FIN01.OGG | 2,612,547 | 450.808 | 2 | 44100 | 64 | 46.4 |
| MUSIC/D_FIN02.OGG | 1,910,600 | 288.77 | 2 | 44100 | 64 | 52.9 |
| MUSIC/D_FIN03.OGG | 2,335,653 | 424.671 | 2 | 44100 | 64 | 44.0 |
| MUSIC/D_FIN04.OGG | 1,954,547 | 339.263 | 2 | 44100 | 64 | 46.1 |
| MUSIC/D_FIN05.OGG | 4,240,776 | 643.959 | 2 | 44100 | 64 | 52.7 |
| MUSIC/D_FIN06.OGG | 1,944,095 | 298.677 | 2 | 44100 | 64 | 52.1 |
| MUSIC/D_FIN07.OGG | 2,070,774 | 427.061 | 2 | 44100 | 64 | 38.8 |
| MUSIC/D_FIN08.OGG | 2,020,122 | 339.408 | 2 | 44100 | 64 | 47.6 |
| MUSIC/D_FIN09.OGG | 2,923,342 | 533.81 | 2 | 44100 | 64 | 43.8 |
| MUSIC/D_FIN10.OGG | 1,573,259 | 267.943 | 2 | 44100 | 64 | 47.0 |
| MUSIC/D_FINEND.OGG | 2,016,681 | 228.545 | 2 | 44100 | 80 | 70.6 |

## Implementation notes for a clean-room engine

- MUS: 140 Hz tick scheduler; ≤16 channels (15 = percussion, instruments ≥128 select percussion patches); per-channel volume is sticky (set on play events); controllers map to GM-ish semantics listed above. Rendering needs either an FM synth driven by the GENMIDI bank (175 patches, double-voice ones need 2 operator pairs) or MUS→MIDI conversion + a GM synth — the catalog's instrument ids are already GM program numbers.
- MIDI (SIGIL / SIGIL II / id1): standard SMF; tempo-map integration in `parse_midi` gives loop durations. No GENMIDI needed if a GM soundfont/synth is present.
- DS SFX: 8-bit unsigned PCM, overwhelmingly 11025 Hz (a handful at 22050 Hz — see CSV); strip the 16-sample head/tail padding DMX added for its mixer, then resample to the output rate. Longest effects are seconds-scale, so full decode-to-RAM is trivial.
- DP PC-speaker: 1 byte per 140 Hz step, 0 = silence; only worth supporting as a novelty fallback (square-wave at the divisor frequency) — every DP lump has a DS counterpart.
- OGG pack: stream-decode (Vorbis), whole-file loop unless external loop points are defined; entry names already follow the D_* music lump convention, so a name-based override table drops straight in.
- DMXGUS is a legacy Gravis patch map; no modern engine needs it.

Files: `catalog_audio.py` (this generator), `wad_summary.csv`, `music_lumps.csv`, `sfx_lumps.csv`, `genmidi_instruments.csv`, `psx_ogg_catalog.csv`. Metadata only — safe for docs/git; the vault itself stays private.
