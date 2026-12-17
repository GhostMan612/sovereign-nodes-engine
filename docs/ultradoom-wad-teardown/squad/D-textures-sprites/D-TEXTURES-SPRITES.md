# Team D — Textures / Flats / Palette / Sprites (UltraDooM squad)

2026-12-16. Source: `~/workspace/wad-vault-local/DOOM.WAD` (chmod 600,
Ultimate Doom v1.9ud) read in place; **nothing extracted**. Evidence is
lump names / sizes / counts / header dimensions / SHA-256 hashes only —
no image payloads, no palette RGB values, no colormap bytes, no
coordinates in any file here. Route B clean-room; no assets in git/shared
space; D5 clones and the main clone untouched. Engine registry checked
read-only via GitHub API at PR #11 head
`4f35ef778bfe9649045a805ce97370c4ec375163` (live-checked 16 Dec; newer
than the `539c7af` in memory) — files read: `Renderer.kt`, `Graphics.kt`,
`Registry.kt`, `VanillaContent.kt`, `Simulator.kt`, `Hud.kt`, `Wad.kt`,
`MapData.kt`, `Id24.kt`. Claims labelled [verified] / [assumed].

Reproduce: `python3 census_textures_sprites.py` then `python3 verify.py`
(stdlib only). Verify checks forbidden extensions/magic bytes (no
png/wad/jpg/gif/zip anywhere in this folder), CSV reconciliation, and
sidedefs/sectors/things against `../../census/census-doom.csv` (36/36
maps match [verified]).

## 1. Source identity [verified]

| | |
|---|---|
| Kind / bytes | IWAD, 12,408,292 |
| MD5 | `c4fe9fd920207691a9f493668e0a2083` |
| SHA-256 | `6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f` |
| Lumps | 2,306 (lump payload sum 12,370,751; remainder header+directory) |
| Maps | 36 (E1M1–E4M9) |

## 2. Lump census by namespace [verified] — `lump-census.csv`, `namespace-summary.csv`

| Namespace | Category | Lumps | Bytes | Distinct names |
|---|---|---:|---:|---:|
| sprites (S_START–S_END) | sprite | 764 | 2,220,668 | 764 |
| patches (P/P1/P2) | patch | 353 | 2,713,040 | 352 |
| flats (F/F1/F2) | flat | 107 | 438,272 | 107 |
| maps | map data (10/map) | 360 | 3,622,871 | 10 |
| maps | map markers | 36 | 0 | 36 |
| global | UI graphic (ST/WI/M_/TITLEPIC…) | 370 | 1,128,844 | 370 |
| global | sound (DS/DP) | 244 | 1,229,785 | 134 |
| global | music (D_) | 45 | 853,307 | 32 |
| global | engine table (PLAYPAL/COLORMAP/PNAMES/TEXTURE1/2/GENMIDI/DMXGUS/ENDOOM) | 8 | 60,788 | 8 |
| global | demo | 4 | 35,008 | 4 |
| global | other (ENDPIC) | 1 | 68,168 | 1 |
| marker | namespace markers | 14 | 0 | 14 |

Duplicate-name facts a loader must survive [verified]: every DS/DP sound
and the E1 music set appear twice with identical size+hash; patch
`SW18_7` appears twice identically (353 patch lumps, 352 distinct).
Engine `WadFile.lump()` is last-definition-wins, so duplicates are
harmless here — but any census/bake tooling must not assume unique names.

## 3. Wall textures [verified] — `textures.csv`, `patches.csv`, usage CSVs

- **287 defined**: TEXTURE1 125 + TEXTURE2 162. **245 used** on sidedefs
  in the 36 maps; **0 used-but-undefined** (no checker-fallback texture
  is ever needed for authored Doom 1 maps). 43,687 sidedef texture refs
  (upper 10,488 / lower 11,719 / middle 21,480) over 42,994 sidedefs.
- Dimensions: widths {8,16,24,32,64,128,256}, heights
  {8,16,24,56,64,72,96,104,112,128} — non-power-of-two heights (72/96/
  104/112) and 24-wide textures exist; renderer wrap/pegging must not
  assume powers of two. Commonest: 64×128 (105), 128×128 (81), 256×128 (34).
- Composition: 980 patch placements total; 102 textures are single-patch;
  max is `LITE3` at 64 placements, then `STONE` 40. `masked` flag is 0
  on all 287 — masked mid-texture transparency comes from patch posts,
  not the texture header.
- PNAMES: 351 names, **all present as patch lumps, all referenced** by
  ≥1 texture. One patch lump is unreachable: `COMP03_9` (in P namespace,
  not in PNAMES). 63 textures are used middle-only (grates/curtains class).
- 42 defined-but-unused textures are fully explained, none are dead
  weight to prune blindly: 4 skies (engine-selected, §6), 23 `SW2*`
  on-states + 2 `SW1*` (`SW1BROWN`, `SW1STARG`), 13 animation frames
  (§5). A bake that strips "unused" textures breaks sky/switch/animation.
- Most-used: `GSTONE1` 3,670 refs/16 maps, `SUPPORT3` 3,380/25,
  `BROWN1` 2,275/17, `MARBLE2` 1,644/7, `METAL` 1,639/19.

## 4. Flats [verified] — `flats.csv`, usage CSVs

- **107 defined, every one exactly 4,096 bytes (64×64)**; **102 used**;
  **0 used-but-undefined**. 11,232 sector flat refs = 5,616 floors +
  5,616 ceilings (one of each per sector, as expected).
- 5 unused flats are all animation middle frames: `FWATER2`, `FWATER3`,
  `LAVA2`, `LAVA3`, `NUKAGE2` — same bake warning as textures.
- Most-used: `CEIL3_5` 724, `FLOOR7_1` 602, `F_SKY1` 581 (579 ceiling +
  2 floor), `DEM1_5` 500, `FLOOR5_1` 463.

Per-episode distinct/refs [verified] (`usage-by-episode.csv`):

| Episode | Textures distinct | Texture refs | Flats distinct | Flat refs |
|---|---:|---:|---:|---:|
| E1 | 100 | 9,740 | 51 | 2,776 |
| E2 | 196 | 11,582 | 91 | 2,922 |
| E3 | 158 | 8,069 | 75 | 2,264 |
| E4 | 98 | 14,296 | 65 | 3,270 |

E2 is the texture-vocabulary peak (techbase+hell mix); E4 reuses a small
vocabulary at the highest density — connective-tissue/Op1–Op2 art
budgets should plan per-episode, not from the 287 global count.
Episode-exclusive textures: E1 8, E2 24, E3 20, E4 4 (lists derivable
from `usage-by-episode.csv`). Per-map detail: `map-usage-summary.csv`,
`texture-usage-by-map.csv`, `flat-usage-by-map.csv`.

## 5. Animation sequences + switches [verified presence; speeds assumed]

Engine table: `Simulator.kt` `Markers.ANIMATIONS` (21 sequences,
frame = `tic/8`) [verified at PR #11 head]. Against this WAD
(`animation-sequences.csv`):

- **13/21 sequences fully present** (every member defined): flats
  NUKAGE1-3, FWATER1-4, LAVA1-4, BLOOD1-3; textures FIREBLU1-2,
  FIRELAV3/FIRELAVA, FIREMAG1-3, FIREWALA/B/FIREWALL, GSTFONT1-3,
  ROCKRED1-3, SLADRIP1-3, BLODGR1-4, BLODRIP1-4. 996 authored refs
  across 1–19 maps each (NUKAGE widest: 172 refs/19 maps, all episodes).
- **8/21 absent** — all Doom II sequences (SWATER, RROCK05-08,
  SLIME01-08, BFALL, SFALL, WFALL, DBRAIN): harmless dead table entries
  for Doom 1, required the moment DOOM2.WAD lands.
- Authored phase: maps do not always author frame 1 (e.g. BLOOD/FWATER
  later frames are authored directly; 13 animation textures + 5 flats
  are never authored at all and exist only as cycle targets). Engine
  `updateAnimation()` rewrites any member to `sequence[tic/8 % n]`,
  i.e. phase-normalizes at tic 0 [verified in code]. Whether that
  matches vanilla phase exactly is [assumed] — flag for D5-adjacent
  visual check, not settled here.
- Uniform 8 tics/frame for every sequence is the engine's documented
  approximation [assumed]; no ANIMATED/SWITCHES lump exists in this WAD
  to contradict it (vanilla hardcodes the table).
- Numeric-name families that are **not** animation (BIGDOOR1-7,
  STARTAN1-3, FLAT*, CEIL*, …) are listed in the CSV with
  `engine_table=0` precisely so nobody "discovers" them as sequences.
- **Switches**: 29 `SW1*` textures, **all 29 `SW2*` on-states present**
  (`switch-pairs.csv`). SW1 authored 373 refs; SW2 authored directly
  53 refs (some maps start in the on state). No SW1/SW2 flip handling
  was found in `Simulator.kt`/`Renderer.kt`/`Graphics.kt`/`Hud.kt`
  [verified for those files] — see missing list M4.

## 6. Sky mapping per episode [verified usage; episode→texture is convention]

- `SKY1`–`SKY4` all defined, each 256×128, 0 sidedef refs (engine-selected).
- `F_SKY1` is a real 4,096-byte flat lump and the sky marker:
  **579 ceiling sectors across 32/36 maps** + 2 floor sectors
  (E4M4, E4M8 — floor-sky edge case a renderer must not crash on).
  Maps with no sky ceiling: E2M2, E2M4, E2M9, E3M7.
- Per episode sky-ceiling sectors: E1 124/1,388 (9/9 maps), E2 25/1,461
  (6/9), E3 156/1,132 (8/9), E4 274/1,635 (9/9). E4 is the sky-heaviest
  episode; E2 barely uses sky. Full table: `sky-by-map.csv`.
- Convention [assumed, standard campaign data per encyclopedia ch06
  §2.3]: E1→SKY1, E2→SKY2, E3→SKY3, E4→SKY4. The WAD itself carries no
  per-map sky assignment lump; this mapping must live in campaign data.

## 7. PLAYPAL / COLORMAP [verified] — `palette-colormap.csv` (hashes only)

| Lump | Bytes | Structure | SHA-256 (whole) |
|---|---:|---|---|
| PLAYPAL | 10,752 | 14 palettes × 256 × RGB, **14/14 distinct** | `0f6f1953…7ffc` |
| COLORMAP | 8,704 | 34 maps × 256 indices, **34/34 distinct** | `ec7ac65a…31b` |

Per-palette (14) and per-colormap (34) SHA-256s are in the CSV so a
bake/renderer can prove it loaded the right tables without this folder
ever holding the values. Engine `Graphics.kt` loads both at full size
with identity/grayscale fallbacks [verified]. Usage gaps are M5 below.

## 8. Sprites vs engine registry [verified] — `sprites.csv`, `sprite-prefixes.csv`, `sprite-registry-crosscheck.csv`, `thing-types-placed.csv`

- **764 sprite lumps, 111 prefixes, 416 frames total. Every frame of
  every prefix covers all 8 rotations** (339 rotation-0 lumps, 191
  mirrored-pair lumps, rest explicit) — **0 incomplete frames**. The
  WAD side is complete; all incompleteness is engine-side.
- Engine registry: `Renderer.kt` `SPRITE_PREFIX` maps 82 thing types →
  78 prefixes (incl. ID24 GHUL/BSHE/CSPI/PPOS/VASS/CYB2, matching
  `VanillaContent.kt` `sprite=` fields; `Registry.kt` `spritePrefix`
  is ID24-only, default = renderer table). 62 of those prefixes exist
  in this WAD; **16 absent** (Doom II/ID24: BOS2, BSPI, CPOS, FATT,
  KEEN, PAIN, SGN2, SKEL, SSWV, VILE + 6 ID24) — correct for Doom 1.
- **49 WAD prefixes are not in the engine table**: weapon view sprites
  (PUNG, PISG/PISF, SHTG/SHTF, CHGG/CHGF, MISG/MISF, SAWG, PLSG/PLSF,
  BFGG/BFGF), projectiles/effects (BAL1/2/7, BFE1/2, BFS1, PLSE/PLSS,
  MISL, PUFF, BLUD, TFOG, IFOG, BOSF, MANF, APLS/APBX), gore/decor
  (GOR1-5, POL1-6, COLU, SMT2, FCAN), BPAK, CLIP, and PLAY (23 frames).
- Placed-thing cross-check (types only, 8,659 things, 97 types):
  33 types / 964 things have no renderer prefix. Excluding starts/DM/
  teleport (464), **500 placed things render as nothing**: gore/dead
  decorations (types 10,12,15,18-29,49-53,59-63), floor lamp 2028 (66),
  backpack 8 (31). Exact type→prefix mapping for gore is [assumed]
  from prefix names; counts are [verified].
- **SGN2 trap**: thing 2006 (super-shotgun pickup class) is placed
  14× in 13 Doom 1 maps but `SGN2` has no lumps in this WAD, so
  `Graphics.sprite()` returns null and it is invisible [verified].
  Conversely `ROCK` (2009) is in the table+WAD but placed 0 times.
- Monster frame counts the renderer currently ignores (it draws frame
  A only, `Renderer.kt:596`): POSS/SPOS/TROO 21, SPID 19, CYBR 16,
  BOSS 15, SARG 14, HEAD 12, SKUL 11, PLAY 23.

## 9. Missing / approximate list for the renderer (priority order)

- **M1 Sky is wrong for E2–E4 [verified in code].** `Renderer.drawSky`
  fallback picks the first of SKY1..SKY4 present in the WAD → always
  SKY1 for vanilla maps (no SKYDEFS/UMAPINFO `skytexture`; Simulator
  only sets `skyTexture` from those). 454/579 sky sectors (E2+E3+E4)
  render the wrong sky. Fix is campaign data: episode→SKY# (§6), plus
  the 2 floor-sky sectors. Sky V mapping (`v = y*height/height`) and
  the 1024-texel comment vs `width*4` code path are approximations to
  reconcile in the same pass.
- **M2 No sprite state animation [verified].** Static frame A only;
  no state→frame table in the registry for vanilla things, no weapon
  psprite prefixes, no PLAY. 416 WAD frames vs 62 prefixes × 1 frame
  used. This is the biggest visual gap after M1.
- **M3 500 placed decorations invisible + SGN2 invisible pickup**
  [verified counts]. Add gore/lamp/backpack prefixes (mapping to be
  confirmed against documented thing table, not guessed) and a
  fallback sprite policy for placed-but-absent prefixes.
- **M4 Switch texture flip not found** in Simulator/Renderer/Graphics/
  Hud [verified for searched files]. 29 pairs ready; SW1 373 refs.
  Confirm absence engine-wide before building it.
- **M5 Palette shifts unused; colormap 33 unreachable [verified in
  searched files].** `Graphics.palette` is always `palettes[0]` —
  damage/bonus/radsuit palettes (1–13) never selected. `shadeIndex`
  caps at 32, so COLORMAP 33 (invulnerability inverse class) is never
  chosen; light diminishing is a self-declared approximation
  (`Renderer.kt:35,216-220`).
- **M6 Animation phase/speed [assumed].** Uniform tic/8 + phase
  normalization (§5) needs one visual/D5-adjacent check; 8 Doom II
  sequences are dead entries until DOOM2.WAD.
- **M7 Spectre fuzz / translucency deferred** (self-declared,
  `Renderer.kt:35`); things stand on sector floor (hanging gore, once
  M3 lands, will sit wrong); sprite cull at depth < 8.
- **M8 Texture decode is a linear TEXTURE1/2 rescan per uncached
  texture** (`Graphics.decodeTexture`) — perf only, cached after first
  use; checker fallback is correct policy and, per §3/§4, never
  triggered by authored Doom 1 content.
- **M9 UI graphics not cross-checked**: 370 global UI lumps censused
  (names/sizes/hashes) but not reconciled against `Hud.kt` expectations
  beyond spot names (STBAR/STFBG/TITLEPIC present). Scope call below.

## 10. Files

`census_textures_sprites.py`, `verify.py`, `summary.json`,
`lump-census.csv` (2,306), `namespace-summary.csv`, `textures.csv`
(287), `flats.csv` (107), `patches.csv` (352), `texture-usage-by-map.csv`,
`flat-usage-by-map.csv`, `usage-by-episode.csv`, `map-usage-summary.csv`
(36), `sky-by-map.csv` (36), `animation-sequences.csv`,
`switch-pairs.csv` (29), `palette-colormap.csv` (50), `sprites.csv`
(764), `sprite-prefixes.csv` (127 = 111 WAD + 16 engine-only),
`sprite-registry-crosscheck.csv` (82), `thing-types-placed.csv` (97).
No png/wad/image/archive files; `verify.py` enforces it.

## Glenn calls

1. M1 sky fix shape: hardcode episode→SKY# in campaign data (my
   recommendation) vs SKYDEFS-style lump — renderer currently supports
   the latter only.
2. M2/M3 priority vs D5: sprite state table + gore prefixes are
   renderer work that does not touch playsim determinism; confirm it
   can proceed parallel to D5 lanes.
3. M9: want the 370 UI lumps reconciled against Hud expectations as a
   follow-up, or is census-only enough?
4. Bake policy: confirm "unused" textures/flats (§3/§4: sky, SW2,
   animation frames) are never stripped by any bake/prune step.
