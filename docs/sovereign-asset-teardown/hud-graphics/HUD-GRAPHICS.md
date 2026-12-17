# Team C — HUD / Graphics / Fonts Teardown

Aggregate metadata only: lump **names, sizes, dimensions, counts**. No lump
payload, decoded pixels, hashes, or lump text in this document, the CSVs, git,
or Drive. Raw sample lumps were extracted vault-only
(`~/workspace/wad-vault-local/asset-teardown/hud-samples/`, dir `0700`,
45 files `0600`) purely to verify the parser; they are not deliverables.

## Scope and method

- Inputs: `~/workspace/wad-vault-local/*.WAD` (8 files, uppercase glob as
  tasked) plus `id1.wad` (explicitly tasked for SBARDEF). Other vault files
  (lowercase `.wad`, `.pk3`, subdirectories) were **not** scanned.
- `inventory_hud_graphics.py` reads each WAD directory (name/offset/size) and,
  for candidate graphics, validates the picture-format header, column-offset
  table, and every column's post chain. It never writes payload to the output
  tree. Re-run: `python3 inventory_hud_graphics.py [--samples <vault-dir>]`.
- Outputs: `hud_graphics_inventory.csv` (1,355 rows, one per matching lump
  occurrence; no duplicate names within any WAD), `hud_graphics_summary.csv`
  (per-WAD/per-category aggregates), `sbardef_aggregate.csv`.
- Result: 1,331 lumps validated as Doom picture format, 18 raw/not-picture
  (all `ST*` prefix collisions, below), 4 `ENDOOM` raw text, 1 `CREDITS`
  text, 1 `SBARDEF` JSON.
- Labels: counts/dimensions/sizes below are **verified** from the directories
  and headers. Statements about how the engine composes screens are the
  standard, well-known engine behaviour, marked *(engine)* where they go
  beyond what a directory listing proves.

## Per-WAD summary

| WAD | Type | Lumps total | HUD/graphics matches | Notes |
|---|---|---:|---:|---|
| DOOM.WAD | IWAD | 2,306 | 368 | Only WAD with `WIMAP0–2`, `WIA*` map markers, `VICTORY2`/`PFUB1–2`/`ENDPIC`, `HELP1`, `M_EPI4` |
| DOOM2.WAD | IWAD | 2,919 | 296 | Reference set: `BOSSBACK`, `HELP`, `CWILV00–31` |
| PLUTONIA.WAD | IWAD | 2,984 | 296 | Same shape as DOOM2; fullscreen lumps 66,888 B variant |
| TNT.WAD | IWAD | 3,101 | 299 | DOOM2 shape + 3 extra `ST*` wall patches (collisions) |
| NERVE.WAD | PWAD | 108 | 9 | Only `CWILV00–08` map names; everything else inherited |
| SIGIL_II_V1_0.WAD | PWAD | 171 | 13 | `TITLEPIC`/`CREDIT`/`HELP1`, `WILV50–58`, `M_EPI6` |
| BETRAY.WAD | PWAD | 11 | 0 | No HUD/graphics lumps |
| TNT31.WAD | PWAD | 11 | 0 | No HUD/graphics lumps |
| id1.wad | PWAD | 2,450 | 74 | Widescreen set + `SBARDEF` (JSON) + `XWILV00–17`; fonts/face/etc. inherited from base IWAD |

The four IWADs each carry a complete, self-contained HUD set; the PWADs only
override the pieces they change and inherit the rest *(engine: later WADs
shadow earlier lumps by name)*.

## Formats

### Doom picture format (1,331 of 1,355 matches)

Everything graphical — fullscreen screens, status bar, face, fonts, menu
words, intermission labels, map names, automap digits — is the same format:

- Header: `u16 width, u16 height, i16 left_offset, i16 top_offset`, then
  `width × u32` column offsets.
- Each column is a chain of *posts* (`u8 top_delta, u8 length, pad, pixels,
  pad`) terminated by `0xFF`. **Transparency is the gaps between posts** —
  there is no alpha and no transparent palette index.
- Pixels are palette indices (palette itself is another team's lump).
- Size identity, verified on the opaque screens:
  `8 + 4·width + Σcolumns (4·posts + pixels + 1)`.
  - 320×200 fullscreen, 1 post/column: **66,888 B** (PLUTONIA, TNT, and
    DOOM's `VICTORY2`/`PFUB1`/`PFUB2`).
  - 320×200 fullscreen, 2 posts/column: **68,168 B** (+1,280 B of post
    overhead; DOOM/DOOM2/SIGIL_II title/credit/help/intermission screens).
    Same dimensions, different encoder — size alone does not identify content.
  - id1.wad widescreen 426×200, 1 post/column: **89,042 B**.
  - `STBAR` 320×32: 13,128 B; id1 `STBAR` 426×32: 17,474 B.
- Offsets are mostly `0,0` for HUD pieces but load-bearing elsewhere: face
  glyphs sit at `left=-5, top=-2/-1`, `AMMNUM*` at `left=-1`, menu save-slot
  markers `M_LS*` at `3,11`, `WIURH0/1` at `-2,15`, `WISPLAT` at `15,11`.
  A reimplementation must honour offsets or the face/cursor will drift.

### Raw / text formats (the exceptions)

- `ENDOOM`: exactly **4,000 B** in all four IWADs, absent from every PWAD
  and id1.wad. Raw 80×25 text screen, char+attribute byte pairs (CP437
  *(engine)*), no picture header.
- `CREDITS` (id1.wad only, 4,055 B): a **text** lump, not a picture — while
  `CREDIT` in the same WAD is the 426×200 picture. The trailing `S` changes
  the format; do not classify by prefix.
- `SBARDEF` (id1.wad only): JSON text, see below.

## Fullscreen screens

| Lump | Present in | Size / dims |
|---|---|---|
| `TITLEPIC` | DOOM, DOOM2, PLUTONIA, TNT, SIGIL_II, id1 | 320×200 (68,168 or 66,888 B); id1 426×200, 89,042 B |
| `CREDIT` | same six | same as TITLEPIC per WAD |
| `HELP1` | DOOM, SIGIL_II | 320×200, 68,168 B |
| `HELP` | DOOM2, PLUTONIA, TNT, id1 | 320×200; id1 426×200 |
| `HELP2` | **nowhere in this set** | — |
| `BOSSBACK` | DOOM2, PLUTONIA, TNT, id1 (not DOOM) | 320×200; id1 426×200 — cast-call backdrop *(engine)* |
| `INTERPIC` | DOOM, DOOM2, PLUTONIA, TNT, id1 | 320×200; id1 426×200 — intermission backdrop *(engine)* |
| `VICTORY2`, `PFUB1`, `PFUB2`, `ENDPIC` | DOOM only | 320×200 (66,888 B except `ENDPIC` 68,168 B) |
| `WIMAP0/1/2` | DOOM only | 320×200, 68,168 B each — episode intermission maps |

Naming trap: `BOSS*` is otherwise the boss sprite family and `END0–6` are
sprites; only `BOSSBACK`/`ENDPIC`/`ENDOOM` are screens.

## Status bar and HUD composition

Logical screen is 320×200 *(engine)*. The classic HUD is a composed strip,
not one image: `STBAR` (320×32, the bar background with baked-in labels and
frames) is drawn at the bottom 32 rows, and every dynamic element is a
separate picture lump blitted over it at fixed coordinates *(engine)*.
id1.wad widens the same design to 426×32 and describes the layout
declaratively in `SBARDEF` instead of hard-coding it.

True status set per IWAD (34 lumps, ~23.5 KB) — identical name set in all
four IWADs:

| Lump(s) | Count | Dims | Role |
|---|---:|---|---|
| `STBAR` | 1 | 320×32 (id1: 426×32) | Bar background/frame |
| `STARMS` | 1 | 40×32 | Arms panel background |
| `STGNUM0–9` | 10 | 4×6 | Small grey digits (arms numbers) |
| `STYSNUM0–9` | 10 | 4×6 | Small yellow digits (ammo counts) |
| `STKEYS0–5` | 6 | 7×5 / 7×7 | Keycard/skull-key icons (3 colours × card/skull) |
| `STPB0–3` | 4 | 35×33 | Face background plates |
| `STDISK`, `STCDROM` | 2 | 16×15, 15×15 | Loading/activity icons |

Plus, counted under fonts/face below: `STTNUM0–9` + `STTPRCNT` + `STTMINUS`
(big red numbers for health/armour/ammo), the 46-lump face set, and
`STCFN*` small font for messages. There is **no** `HU*`/`FONT*` lump family
in any scanned WAD — HUD text is `STCFN*` plus pre-rendered word graphics.

### `ST*` is not a reliable prefix (verified collision)

A bare `^ST` match over-counts every WAD. Excluded as
`st_prefix_collision` in the CSV (kept for audit, not in HUD totals):

- IWADs: `STEP03–10` (32×8 wall patches, picture format), `STEP1`/`STEP2`
  (4,096 B raw 64×64 flats — 2 of the 18 not-picture lumps), `STIMA0`
  (stimpack sprite). TNT adds `STONEW1`, `STONEW5`, `STWALL` (128×128 patches).
- id1.wad: 47 collisions (391,391 B) — `STC*/STG*/STMIA0` sprites,
  `STEP*`/`STEPWAL*`/`STOBRIK*`/`STOCIT*` wall patches (up to 128×256),
  and 10 raw 4,096 B flats (`STEP3–8`, `STEPWOD*`).

Same trap elsewhere: `AMMOA0` (ammo sprite) vs `AMMNUM*`; id1 `WIN1_1` etc.
(window patches) vs intermission `WI*` — the underscore is the tell.

## Face (`STF*`, 46 lumps per IWAD, ~41 KB)

A complete state machine encoded in names *(engine semantics)*:

- 5 health tiers (`0` healthiest … `4` near death) × 8 expressions:
  `STFST{tier}{0,1,2}` straight/look-left/look-right idle,
  `STFTL{tier}0`/`STFTR{tier}0` glance, `STFOUCH{tier}` pain,
  `STFEVL{tier}` pickup grin, `STFKILL{tier}` rampage = 40 lumps.
- `STFGOD0` (invulnerable), `STFDEAD0` (dead) = 2.
- `STFB0–3` background plates, 35×31 = 4. (With `STPB0–3` above, two
  4-plate background sets bracket the face window.)
- Face glyphs are ~24×29–31 (glances up to 30 wide) at offset `(-5,-2)` —
  the offset, not the size, aligns them in the 35-wide window.

## Fonts

Three digit fonts + one text font; **there is no big letter font** — every
word on screen (menu entries, intermission labels, map names) is a
pre-rendered picture lump. That is the single biggest structural fact for a
reimplementation: text layout is mostly blitting word images.

| Family | Count/IWAD | Dims | Notes |
|---|---:|---|---|
| `STCFN033–095` + `STCFN121` | 64 | mostly 8×7 cell, variable width 4–9 | Small text font. Suffix is the **decimal ASCII code**: 33 `!` … 95 `_` (uppercase only; lowercase is folded *(engine)*), plus out-of-sequence 121. ~7.3 KB total |
| `STTNUM0–9`, `STTPRCNT`, `STTMINUS` | 12 | 14×16 (`1` is 11 wide; minus 8×6 at top offset −5) | Big red HUD numbers + `%` + `−` |
| `STGNUM0–9` / `STYSNUM0–9` | 10 + 10 | 4×6 | Small grey / yellow digits (above) |
| `WINUM0–9`, `WIPCNT`, `WICOLON`, `WIMINUS` | 13 | 11×12 (`1` 7 wide) | Intermission tally digits + `%`, `:`, `−` |
| `AMMNUM0–9` | 10 | 3×5 (`1` 2 wide), offset `left=-1` | Automap mark digits, smallest font in the set |

Digit `1` is narrower in every family — numbers are variable-width,
right-aligned by the engine *(engine)*, so a fixed-cell renderer will
misalign health/ammo readouts.

## Menu (`M_*`)

45 lumps per DOOM2-family IWAD (46 in DOOM: adds `M_EPI4`; SIGIL_II adds
`M_EPI6`; id1 overrides only `M_DOOM`, `M_EPI1`, `M_EPI2`), ~104 KB/IWAD.

- `M_DOOM` logo 125×60 (DOOM 6772 B variant; id1 145×68, 10,399 B).
- `M_SKULL1`/`M_SKULL2` cursor, 20×19, two-frame animation *(engine)*.
- Word labels are uniformly **15 px tall** (`M_NGAME`, `M_OPTION`,
  `M_QUITG`, `M_EPI1–4`, skill names `M_JKILL`…`M_NMARE`, options
  `M_SFXVOL`/`M_MUSVOL`/…), widths 87–263 px by word length.
- Slider pieces `M_THERML/M/R` (6×13, 9×13, 6×13) + `M_THERMO` knob 5×11;
  toggles `M_MSGON`/`M_MSGOFF`, `M_GDHIGH`/`M_GDLOW` (12 px tall, offset
  `top=-3`); save-slot markers `M_LSLEFT/CNTR/RGHT` 8×14 at offset `(3,11)`;
  `M_PAUSE` 69×15.

## Intermission (`WI*`) and map names

DOOM2-family (36 `WI*` lumps/IWAD, ~23 KB): tally-screen word labels, all
12 px tall — `WIOSTK`, `WIOSTI`, `WIOSTS`, `WIOSTF`, `WITIME`, `WIPAR`,
`WIMSTT`, `WIENTER`, `WIF` (92×12), `WISUCKS`, `WIFRGS`, `WISCRT2`,
deathmatch `WIP1–4`/`WIBP1–4` player labels, `WIKILRS` (8×53, vertical),
`WIVCTMS`, `WIMSTAR`, plus the `WINUM*` digit set above. Backdrop is
`INTERPIC`; the next map's name is a `CWILV*` lump.

DOOM adds the episode-map layer (97 `WI*` + 3 `WIMAP*`): `WIA{episode}
{map}{frame}` location markers — 58 lumps (episode digit 0: 30, 1: 10,
2: 18), mostly 8×8–16×16 with a few large animated pieces (up to 232×24,
7,664 B) — plus `WIURH0/1` "you are here" (60×15, offset `(-2,15)`) and
`WISPLAT` (28×22, offset `(15,11)`).

Map-name graphics are 12 px tall (one CWILV is 11), width by title length, one lump per map,
numbering is **zero-based map index in the name**:

| Family | WADs | Count | Indices | Width range |
|---|---|---:|---|---|
| `WILV##` | DOOM | 36 | 00–08, 10–18, 20–28, 30–38 (episode×10+map, gaps at x9) | 36–252 |
| `WILV##` | SIGIL_II | 9 | 50–58 | — |
| `CWILV##` | DOOM2 / PLUTONIA / TNT | 32 | 00–31 contiguous | 60–251 |
| `CWILV##` | NERVE | 9 | 00–08 | all 256 wide (fixed-width plates) |
| `XWILV##` | id1 | 16 | 00–07, 10–17 (two episodes of 8) | 64–230 |

## Automap

Only `AMMNUM0–9` (above) is automap-specific graphics; the map itself is
line-drawn by the engine *(engine)*. 10 lumps, ~0.5 KB per IWAD; absent
from PWADs/id1 (inherited).

## `SBARDEF` in id1.wad (aggregate only)

Present **only** in id1.wad; no other scanned WAD has one. It is **JSON**,
not the ZDoom text dialect: 59,292 B, 1,955 lines. Structural aggregates
(full counts in `sbardef_aggregate.csv`; no layout values reproduced):

- 3 status-bar definitions (3× `canvas`/`height`/`fullscreenrender`/
  `fillflat`/`face`/`facebackground`), i.e. multiple HUD variants declared
  side by side rather than one hard-coded bar.
- 92 element nodes (92× `x`/`y`/`alignment`/`tranmap`/`translation`/
  `conditions`), 95 `children` arrays, 126 `condition` entries.
- Element kinds by key: 62 `graphic` (each with a `patch` name), 18
  `number`, 20 `font` references with 20 `maxlength`, 2 `percent`.
- 3 named number fonts with lump-name stems: `BigRed:STT`,
  `SmallGrey:STG`, `SmallYellow:STYS` — confirming the stem+`NUM`+digit
  construction (`STTNUM#`, `STGNUM#`, `STYSNUM#`).
- Referenced lump names (names only): `STBAR`, `STARMS`, `STGNUM2–7`,
  `STYSNUM2–7` (arms digits as graphics), `STKEYS0–8` — **nine** key icons,
  three more than the classic `STKEYS0–5`, and none of `STKEYS*` is in
  id1.wad itself (supplied by the base game), plus ammo/armour sprite icons
  `CLIPA0`, `SHELA0`, `ROCKA0`, `FTNKA0`, `ARM1A0`, `ARM2A0` (×2 each) —
  the modern HUD reuses world sprites as inventory icons.

## Naming system (summary)

8-char lump names are `PREFIX + MNEMONIC + INDEX`, prefix = subsystem:
`ST` status, `STF` status face, `STCFN` status font char (ASCII code),
`M_` menu, `WI` intermission, `WIA` intermission animation, `AMMNUM`
automap number, `WILV/CWILV/XWILV` map name (letter = game/episode set).
Digit suffixes encode variant/state/tier/index, never decoration. The
exceptions that bite: `CREDIT` (picture) vs `CREDITS` (text), `HELP` vs
`HELP1` by game, and the `ST*`/`WI*`/`AM*`/`BOSS*`/`END*` collisions above
— classify by exact name sets, not prefixes.

## Implications for a sovereign reimplementation

1. One picture decoder (column posts + offsets + palette indices) covers
   98% of HUD/graphics; add raw 80×25 text for `ENDOOM` and JSON parsing
   for id1-style `SBARDEF`.
2. Budget for pre-rendered word graphics, not a text renderer, for menus /
   intermission / map names; real text only needs `STCFN*` (uppercase,
   ASCII 33–95) and the four digit fonts, all variable-width.
3. Face is a 46-lump state machine (5 tiers × 8 expressions + god/dead +
   backgrounds) — data-driven by name pattern.
4. Support both 320-wide and 426-wide (widescreen) fullscreen/`STBAR`
   variants; do not infer dimensions from lump size (66,888 vs 68,168 B
   fullscreen screens are the same 320×200).
5. PWAD override semantics are essential: NERVE/SIGIL_II/id1 ship almost no
   HUD lumps and rely on name shadowing over a base IWAD set.
