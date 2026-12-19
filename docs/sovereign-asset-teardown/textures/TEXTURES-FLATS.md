# Textures / Flats — asset teardown (Team A)

Clean-room: public WAD format layout + inspection of lump directories, definition
lumps, and patch column/post structure only. No Doom source read. **No payload
copied out of the vault** — this file, the CSV, and the JSON carry counts, names,
and sizes only. No decoded sample images were produced (post-walk validation
below made them unnecessary); `~/workspace/wad-vault-local/asset-teardown/`
exists (0700) if a later pass wants vault-only samples.

Inspector: `inspect_textures.py` (rerunnable, ~15 s) →
`textures_flats_aggregate.csv` (one row/WAD) + `textures_flats_detail.json`
(distributions, prefix families, ANIMATED/SWITCHES records, name lists).

## Format as found in the data

- **PNAMES**: `count i32`, then `count` × 8-byte names. A texture's patch
  reference is an *index into PNAMES*, never a lump name directly — so PNAMES
  order is load-bearing and a PWAD that replaces TEXTURE1/2 must ship a PNAMES
  whose indices still line up with the IWAD patches it reuses (see SIGIL below).
- **TEXTURE1 / TEXTURE2**: `count i32`, `count` × `i32` offsets, then entries:
  `name[8], masked i32, width i16, height i16, columnDirectory i32,
  patchCount i16`, then per patch `originX, originY, patchIndex, stepDir,
  colormap` (5 × i16 = 10 B). TEXTURE2 is simply a second table (Doom 1-style
  split); both are merged into one namespace. Observed: `masked` = 0 on every
  texture in every WAD; `colormap` = 0 on every patch ref; `stepDir` = 1 on
  every ref in IWADs/id1, = 0 on every ref in both SIGIL PWADs (tooling
  difference, semantically ignored in practice — but a byte-faithful re-emitter
  must preserve it per-file).
- **Patch picture** (the lump a PNAMES entry names): `width, height, leftOffset,
  topOffset` (i16 ×4), `columnOfs[width]` i32, then per column a post list:
  `topDelta u8` (255 = end), `length u8`, pad byte, `length` indexed pixels,
  pad byte. Transparency is *absence of posts* — gaps between posts and columns
  with no posts. There is no alpha, no transparent palette index.
  `leftOffset/topOffset` are sprite-style anchors; texture composition ignores
  them and uses the TEXTURE entry's originX/Y (ranges observed anyway: left
  −4..128, top −2..139).
- **Flat**: raw 64×64 indexed pixels = 4096 B, no header, no transparency,
  between `F_START`/`F_END` (sub-markers `F1_START` etc. inside). Every flat
  lump found is exactly 4096 B — zero exceptions across 1,095 flat lumps.
- **ANIMATED** (Boom, only where present): 23 B records
  `type u8 (0=flat, 1=texture), lastName[9], firstName[9], speed i32` (tics/frame).
  The sequence is *every lump/table entry between first and last in directory
  order* — ordering in the WAD is part of the definition.
- **SWITCHES** (Boom, only where present): 20 B records
  `firstName[9], secondName[9], episode i16`. In data, first is always the
  `SW1…` name, second the matching `SW2…`.

## Per-WAD counts

| WAD | type | TEXTURE1 | TEXTURE2 | textures | PNAMES | patches present / missing | flats | ANIMATED | SWITCHES |
|---|---|---|---|---|---|---|---|---|---|
| DOOM.WAD | IWAD | 125 | 162 | 287 | 351 | 351 / 0 | 107 | — | — |
| DOOM2.WAD | IWAD | 428 | 0 | 428 | 469 | 469 / 0 | 147 | — | — |
| PLUTONIA.WAD | IWAD | 505 | 0 | 505 | 547 | 547 / 0 | 147 | — | — |
| TNT.WAD | IWAD | 562 | 0 | 562 | 666 | 666 / 0 | 147 | — | — |
| SIGIL_v1_21.wad | PWAD | 125 | 165 | 290 | 354 | 3 / 351 | 0 | — | — |
| SIGIL_II_V1_0.WAD | PWAD | 125 | 179 | 304 | 368 | 17 / 351 | 1 | 23 | 40 |
| id1.wad | PWAD | 481 | 1351 | 1832 | 1792 | 1325 / 467 | 273 | 49 | 85 |
| id1-res.wad | PWAD | 481 | 1351 | 1832 | 1792 | 1325 / 467 | 273 | 49 | 85 |
| BETRAY / NERVE / TNT31 / id1-weap | PWAD | 0 | 0 | 0 | 0 | — | 0 | — | — |

Key structural reads:

- **PWAD texture tables are full replacements, not deltas.** SIGIL ships a
  complete 290/304-entry table + 354/368-entry PNAMES but only 3/17 patch
  lumps; the other 351 PNAMES entries resolve against the IWAD loaded beneath
  it. Same for id1: 467 of 1792 patches are expected from the base IWAD.
  Engine implication: lump resolution is a merged namespace across the whole
  load order (later WAD wins per name), and TEXTURE/PNAMES must be taken from
  the *last* WAD that provides them while patches resolve by name across all.
  Coverage stats below therefore split "resolved in-file" vs "unresolved
  (external)" — unresolved is not transparent, it is not-yet-loaded.
- **P_START/P_END markers are not authoritative.** Marker-region lump counts
  differ from PNAMES-present counts in both directions (DOOM 353 vs 351,
  PLUTONIA 546 vs 547, TNT 664 vs 666, id1 1389 vs 1325 with duplicate names).
  Resolve patches by PNAMES name lookup, never by marker region.
- Duplicate texture names: none anywhere except id1 (1 duplicate across its
  1832). Duplicate flat names: none. Later-definition-wins is still required
  for cross-WAD overrides.
- Map-only PWADs (BETRAY, NERVE, TNT31, id1-weap) carry no texture/flat data
  at all — they inherit everything.

## Texture size distribution

Overwhelmingly **64×128** (DOOM 105/287, DOOM2 235/428, TNT 272/562,
id1 615/1832), then 128×128, then 256×128. Widths are power-of-two almost
without exception (DOOM 286/287 — one 24-wide; SIGIL_II 302/304 — one 24, one
362-wide sky; DOOM2/PLUTONIA/TNT/id1 100%). Heights are 128 in ~80–90% of
entries; the rest are mostly 72 (door-height), 112, 96, 64, 32, 16, 8 — i.e.
heights are *not* reliably power-of-two (DOOM 261/287, id1 1630/1832) and
72/112/104/56/24 all occur. Extremes: 1024×128 skies (TNT all three, PLUTONIA
SKY2, id1 SKYA2 + GRAYLONG), 512×512 in id1 (ZZZGATE1–3), 256×240 / 362×240
SIGIL skies. An engine must not assume ≤256 width, ≤128 height, or pow2 height;
width pow2 is a tiling convenience, not a format guarantee (24 and 362 prove it).

## Patch composition

- Patches/texture: 1 patch is the mode everywhere (DOOM 102/287, DOOM2 248/428,
  id1 1022/1832); 2–6 patches cover most of the rest; long tail to a hard
  observed max of **64** (LITE3, 32×128, in every WAD that carries the classic
  set — 64 one-column-ish light strips). COMP2 uses 24, id1 GRAYLONG 43,
  GRAYROT6 34. Composite-at-load into a single image per texture is clearly the
  intended model; per-frame patch compositing would be wasteful and the
  64-patch case shows why.
- Distinct patches actually referenced ≈ all of PNAMES (DOOM 351/351,
  DOOM2 469/469, TNT 663/666, PLUTONIA 538/547): PNAMES carries almost no dead
  entries in IWADs.
- Origins: originX −124..1008, originY −113..124 across the set. Negative
  origins are common (id1: 250 negative-X refs, 43 negative-Y; DOOM 18/17) and
  **105–354 refs per WAD extend beyond the texture rectangle** (clipped at
  composite time). Compositing must clip on all four sides and allow a patch
  to be mostly off-canvas; origin is a signed offset, not a position inside.
- Patch pictures themselves: post-walk parse errors = **0** across every patch
  in every WAD. Opaque fraction of patch bounding boxes: DOOM 98.1%,
  DOOM2 98.6%, PLUTONIA 98.8%, TNT 93.6%, id1 89.5% — wall patches are nearly
  solid rectangles; transparency is a small, deliberate feature (grates, vines,
  midtextures), not the norm. Max posts in one column: 13 (classic IWADs),
  19 (TNT), 24 (id1). "Tall patch" posts (topDelta+length > 254): 0 in all
  classic WADs, 178 in id1 — a modern-content encoder writing >254-tall
  columns exists in id1, so the decoder needs the relative-topDelta (tall
  patch) rule even though vanilla data never exercises it.

## Transparency / masked

- The TEXTURE `masked` flag is 0 everywhere — it carries no information in
  this corpus; do not gate masked rendering on it.
- Real transparency = composite coverage < 100%. Of fully-resolved textures:
  DOOM 274 full / 13 partial, DOOM2 417/11, PLUTONIA 490/15, TNT 516/46,
  id1 817/218 (of 1035 resolved; 797 unresolved-external). Mean coverage
  99.0 / 99.2 / 99.0 / 97.1 / 92.0 %. Partial-coverage textures are the
  midtexture/grate family; they need per-pixel alpha-test (or column/post
  rendering) on two-sided lines, while full-coverage textures can take the
  opaque fast path. Classification must be computed from the composite, not
  read from a flag. Empty columns inside resolved textures: 0 in DOOM/DOOM2/
  PLUTONIA, 442 in TNT, 799 in id1 — fully-transparent columns occur and a
  column renderer must skip, not crash on, them.
- Flats have no transparency at all (raw 4096 B); the sky flat is a sentinel
  name (`F_SKY1`), not a transparent flat.

## Tiling / pegging implications

- Horizontal tiling: widths are pow2 in practice (8…1024) so `x & (w-1)` works
  on this corpus, but 24- and 362-wide textures exist — implement modulo, use
  mask only as a fast path after checking.
- Vertical: heights like 72/112/104 mean vertical repeat is *not* a mask
  operation; wall rendering repeats by texture height with the sidedef's
  y-offset and pegging flags deciding phase. **Pegging itself is not in the
  texture data** — upper/lower-unpegged flags and x/y offsets live on map
  sidedefs/linedefs (map team's territory). What texture data dictates:
  default height 128 against typical wall heights, door textures at 72/112
  that must align to floor/ceiling exactly once (pegging exists precisely
  because these don't tile), and skies at 128/240 tall that are never tiled
  vertically.
- Flats tile at exactly 64×64 in world space, aligned to the world grid
  (not to the sector) — implied by the fixed 4096 B size and absence of any
  offset field.

## Animated textures / flats

- **No ANIMATED/SWITCHES lumps in any IWAD** — in the classic set, animation
  sequences are engine-side knowledge keyed by name, not data. The names are
  present (below), the sequencing is not in the WAD.
- SIGIL_II ships ANIMATED (23 records: 9 flat, 14 texture, all speed 8) and
  SWITCHES (40 records, episodes 1/2/3 = 19/10/11) — i.e. it re-declares the
  classic sequences as data for Boom-style ports, plus FLMWAL01–03.
- id1 ships ANIMATED (49 records: 18 flat, 31 texture) and SWITCHES (85,
  episodes 38/27/20). Speeds: mostly 8 tics, GSTEYE/MARBEYE/SKINEYE 32,
  ZZZWARP 4. Notable id1-only sequences: conveyors (CONVNA/CONVSA), BLAVA A/B/C
  lava flats, FBLOOD/SBLOOD, COMP*ON computer banks, eye walls (GSTEYE1–6
  etc.), LAVAWAL, NUKSOUL1–6, SKYA4→SKYA4Z (27-frame sky sequence — the
  sequence is defined by table order between the endpoints, names alone
  would not sort it).
- Classic name families present in IWADs (sequence implied by naming only):
  flats NUKAGE1–3, FWATER1–4, LAVA1–4, BLOOD1–3, SLIME01–16 (four groups of
  4 in ANIMATED terms), RROCK05–08; textures BLODGR1–4, BLODRIP1–4,
  SLADRIP1–3, FIREWALA/B/FIREWALL, FIRELAVA/FIRELAV2–3, FIREMAG1–3,
  FIREBLU1–2, GSTFONT1–3, ROCKRED1–3, DBRAIN1–4, WFALL1–4 (PLUTONIA/TNT/id1).
  Engine takeaway: support ANIMATED/SWITCHES data when present, and carry a
  built-in classic table for IWADs that lack them; the SIGIL_II/id1 records
  are a ready-made, data-sourced version of that table (names/speeds only).

## Switches

SW1/SW2 texture pairs, perfectly paired by suffix in every WAD: DOOM 29+29,
DOOM2/PLUTONIA/TNT 40+40, SIGIL 29+29, id1 85+85. Zero unpaired. Where a
SWITCHES lump exists it lists pairs with an episode gate (which episodes the
switch texture is valid in — a map/episode availability concept, not a
rendering one). SIGIL_II's SWITCHES lists 40 pairs while its table holds only
29 SW1 names — the lump describes the *combined* IWAD+PWAD namespace, another
proof that these lumps are written against the merged load order.

## Sky

- Sky textures: DOOM SKY1–4, DOOM2/PLUTONIA/TNT SKY1–3, SIGIL adds SKY5
  (256×240) + SKY5_ZD (256×128) and SIGIL_II SKY6 (362×240) + SKY6_ZD — the
  `_ZD` variants are 128-tall fallbacks for ports without tall-sky support,
  selected by name convention, not by a flag. TNT skies are 1024×128
  (4 patches each), PLUTONIA SKY2 1024×128 / SKY3 512×128, classic 256×128
  single-patch. id1 has 48 SKY* textures including the animated SKYA4 family.
- Sky flat: `F_SKY1` in every IWAD (the ceiling/floor sentinel that means
  "draw sky here"); absent from SIGIL/id1 flat lists (inherited / not needed).
  Which SKY texture a map uses is episode/map data, not in these lumps.

## Naming conventions

8-char uppercase, prefix = material family, suffix = variant/number:
textures SW1/SW2 (switches, largest family: 58–172), COMP*, LITE*, SKIN*,
DOOR*/BIGDOOR*, FIRE*, GRAY*, STAR*/STARTAN*, STEP*, BLOD*, MARB*, WOOD*,
BRIC*, CEMENT*, ICKWALL*, TEKWALL*, SP_DUDE* (relief faces), ZZ* (id1/TNT
overflow namespace: ZZZWARP, ZZZGATE, ZZWO*, ZZZF*), KG*/KC* families in id1.
Flats: FLAT*, FLOORn_m, CEILn_m, DEMn_m, TLITE*, MFLR/SFLR (metal/step floors),
GATE*, CONS*, RROCK*, SLIME*, plus liquid names (FWATER/LAVA/BLOOD/NUKAGE).
Underscore separates family from sub-index in flats (FLOOR4_6) but is rare in
textures (SP_DUDE1, SKY5_ZD). Numeric suffixes are variant IDs, *not* reliably
animation frames (BIGDOOR1–7, CEMENT1–6, STEP1–6 are static variants) —
animation must come from ANIMATED/built-in table, never inferred from
numbering alone.

## Engine requirements distilled

1. Merged multi-WAD namespace; TEXTURE1/2+PNAMES from last provider, patches
   and flats by name across load order; PWAD tables are complete replacements.
2. Composite patches→texture at load, signed origins, clip all sides,
   ≤64 patches/texture, preserve stepDir/masked/colormap bytes if re-emitting.
3. Compute per-texture coverage; alpha-test path only for partial textures;
   ignore the masked flag.
4. Patch decoder: column/post walk, empty columns, tall-patch relative
   topDelta (id1 exercises it; vanilla doesn't).
5. No size assumptions: width 8–1024 (non-pow2 occurs), height 8–512
   (non-pow2 common); modulo tiling with pow2 fast path.
6. Flats: fixed 64×64 raw, world-grid aligned, F_SKY1 sentinel.
7. Animation/switches: ANIMATED/SWITCHES when present (sequence = table/
   directory order between endpoints), built-in classic table otherwise;
   SW1↔SW2 pairing by suffix is exact in this corpus.
8. Sky: name-selected (SKY1…/SKY5_ZD fallbacks), up to 1024 wide / 240 tall,
   never vertically tiled; map→sky assignment lives outside these lumps.
