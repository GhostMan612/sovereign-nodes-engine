# Sprites & Palette — Clean-Room Aggregate Teardown (Team B)

Scope: `S_START`..`S_END` sprite namespaces, `PLAYPAL`, and `COLORMAP` in the
private WADs under `~/workspace/wad-vault-local/`. **Aggregate statistics only**
— no lump payload, no decoded images, no full palette/colormap tables in this
document or the CSVs. Reproduce with `analyze_sprites_palette.py` (reads the
vault, writes the CSVs beside it; pixel indices are tallied in memory and
discarded). Labels: **[data]** = measured from the lumps; **[engine]** =
behavioural implication for a clean-room renderer, not measured here.

## 1. Scope finding

Of 12 `.wad` files in the vault, exactly four carry `S_START`/`S_END` +
`PLAYPAL` + `COLORMAP`, and all four are IWADs: `DOOM.WAD`, `DOOM2.WAD`,
`PLUTONIA.WAD`, `TNT.WAD` **[data, scope.csv]**. The PWADs (`BETRAY`, `NERVE`,
`SIGIL*`, `TNT31`) carry none of the three — they inherit sprites and palette
from whichever IWAD they are loaded over. `id1.wad`/`id1-res.wad` use
`SS_START`/`SS_END` (a different, conversion-style namespace) and no
`PLAYPAL`/`COLORMAP`; excluded from this teardown. **No WAD in the vault
contains a `TRANMAP`** (see §7).

Headline identity result **[data]**: `PLAYPAL` (sha256 prefix
`0f6f1953cc6eb502`) and `COLORMAP` (`ec7ac65a637e8a0d`) are **byte-identical
across all four IWADs**. There is one palette and one colormap for the whole
family; per-WAD rows below differ only where sprites differ. `PLUTONIA` and
`TNT` sprite sets are likewise pixel-identical to each other, and
`DOOM2` differs from them in only 3 of 1,381 sprites (100.000% pixel-index
agreement to 3 dp) despite most lump bytes differing — the difference is
column/post encoding order and pad bytes, not imagery **[data,
cross_wad_sprites.csv]**. `DOOM`'s 764 sprites are a strict name-subset of
`DOOM2`'s 1,381 (617 added, 0 removed; 5 shared sprites have any pixel-index
difference, 99.971% agreement).

## 2. Sprite counts, prefixes, frames

| WAD | sprite lumps | prefixes (4-char) | prefix×frame pairs | frame letters |
|---|---|---|---|---|
| DOOM | 764 | 111 | 416 | A–W |
| DOOM2 / PLUTONIA / TNT | 1,381 | 138 | 628 | A–Z, `[`, `\`, `]` |

**[data, sprites_summary.csv / sprite_prefixes.csv / sprite_frames.csv]**

- Every lump parses as a valid picture (0 malformed) and every name conforms
  to `XXXX` + frame + rotation, optionally + frame + rotation (mirrored pair).
  Zero nonconforming names in any IWAD.
- Frames per prefix: median 2, max 23 (DOOM) / 29 (DOOM2 family). The
  distribution is bimodal: 51 of 138 DOOM2 prefixes have a single lump
  (pickups, decorations, effects), while a handful of actor prefixes carry
  50–145 lumps. No prefix has a gap in its frame-letter sequence
  (letters always run contiguously from A).
- Frame letters past Z (`[ \ ]`) exist only in the DOOM2 family — the frame
  alphabet is ASCII-contiguous, not A–Z only. A clean-room loader must accept
  at least `A`–`]` as frame characters **[engine]**.

## 3. Rotations and mirroring — completeness is total

Naming: rotation `0` = same image from all angles; `1`–`8` = eight compass
views (1 = facing viewer). A lump named with two frame/rotation pairs
(e.g. `…A2A8`) supplies view 8 as a horizontal mirror of view 2.

| | DOOM | DOOM2 family |
|---|---|---|
| omni (rot 0) lumps | 339 | 472 |
| single directional lumps | 234 | 570 |
| mirrored-pair lumps | 191 (25.0%) | 339 (24.5%) |
| prefix×frame pairs: omni-only | 339 | 472 |
| prefix×frame pairs: full 1–8 | 77 | 156 |
| partial / front-only / mixed | **0 / 0 / 0** | **0 / 0 / 0** |

**[data]** Completeness is absolute: every animated frame is either fully
omni-directional or has all eight views. There are no partial rotation sets
to fall back for in stock data — but note this is a property of the *assets*,
not a format guarantee; PWAD sprites can be partial **[engine]**.

View counts are perfectly uniform: in DOOM2 each rotation 1–8 is supplied
exactly 156 times (once per directional frame), and mirroring is what makes
that affordable — lump-level rotations 6/7/8 appear only 69 times each as
primary names, the rest arriving as the mirrored half of 2/3/4 lumps.
Roughly a quarter of all sprite lumps do double duty via mirroring, saving
~339 lumps (~20% of the unmirrored total) in DOOM2 **[data]**. A renderer
must implement mirror-flip rendering of the second pair; it is not optional
optimisation, it is how a fifth of the views exist **[engine]**.

## 4. Geometry: sizes, offsets, posts

Picture format per lump: int16 width/height/left/top header, per-column
offsets, then posts (vertical opaque runs; gaps = transparency). Transparency
is binary — there is no alpha channel anywhere in the format **[data]**.

Size distribution (DOOM2 family; DOOM similar) **[data,
sprite_size_distributions.csv]**:

- Width: median 51, p90 101, max 257. Height: median 58, p90 97, max 151.
  No sprite exceeds 254 rows, so tall-sprite post-encoding edge cases never
  trigger in stock data.
- Max-dimension buckets: ≤16: 46 · 17–32: 63 · 33–64: 560 · 65–128: 639 ·
  129–256: 72 · >256: 1. The bulk of the set is 33–128 px — authored around
  a ~64 px actor scale, consistent with a 320×200 framebuffer where a
  humanoid at conversational distance is tens of pixels **[engine]**.
- Lump bytes: median 2,040, mean 2,716, max 18,548. Whole DOOM2 sprite set
  ≈ 3.75 MB encoded, 2,750,790 opaque pixels total.
- Opaque coverage of the bounding box: median 51%, p10 31%, p90 74%. Half
  the rectangle is transparent on a typical sprite — post encoding (median
  84 posts/sprite) is doing real work vs. a raw rectangle, and silhouette
  shape is carried entirely by post gaps **[data]**.

Offsets (anchor point) **[data, sprite_offset_groups.csv]**:

- `left/width` median 0.49, IQR 0.45–0.51: horizontally centred anchor for
  essentially everything.
- `top/height` median 0.94, IQR 0.91–0.96: the origin sits at/near the
  feet. 154 DOOM2 sprites have `top > height` (origin below the image —
  floating/flying things whose sprite hangs above their floor position).
- 50 DOOM2 sprites (39 in DOOM) have negative left and/or top (medians
  left −112, top −95; median size 85×74): the HUD view-weapon group, anchored
  for screen-space placement rather than world billboarding. A loader must
  not clamp offsets to the image rectangle **[engine]**.

Palette-index usage across all sprite pixels **[data,
sprite_palette_index_usage.csv]**: 254 of 256 indices used in DOOM/DOOM2
(253 in PLUTONIA/TNT); index 255 never appears in sprites; index 0 is 2.2%
of opaque pixels. Top-10 indices are only ~19–21% of pixels — usage is
broad, no small "sprite sub-palette" exists.

## 5. PLAYPAL: 14 palettes, one base + 13 full-screen shifts

Structure **[data, playpal_summary.csv]**: 10,752 bytes = **14 palettes ×
256 colours × RGB**, no remainder, identical in all four IWADs. Palette 0 is
the base: 249 distinct colours in 256 slots (7 duplicate slots), 43 exact
grayscales, 2 black slots, 4 white slots, mean luminance 107.3, median 97.9,
mean saturation 0.54, 43 slots darker than luminance 32, 36 brighter than 200.

Palettes 1–13 are not alternate art palettes; they are precomputed
full-screen tint shifts of palette 0 **[data, playpal_shifts.csv]** — every
one changes ≥255 of 256 slots:

| palettes | role | mean ΔRGB at strongest | character |
|---|---|---|---|
| 1–8 | damage (red) | +100.8 / −87.9 / −76.5 (pal 8) | 8-step ramp, near-linear: mean shift magnitude 22.6 → 184.8 in ~23-unit steps |
| 9–12 | pickup (gold) | +36.9 / +43.1 / −8.8 (pal 12) | 4-step ramp, magnitude 19.8 → 81.5 |
| 13 | radsuit (green) | −17.0 / +19.3 / −10.3 | single fixed tint, magnitude 31.7 |

The damage ramp is strikingly linear in palette index — each step adds
≈ +12.6 R / −11 G / −9.6 B mean — i.e. intensity is quantised to 8 levels
and the engine picks a level, it does not blend **[data + engine]**. Because
the shift lives in the palette, the whole framebuffer (world, sprites, HUD)
tints at zero per-pixel cost; a clean-room renderer should replicate as a
post-process tint or palette swap, with the same 8/4/1 quantisation, or
damage feedback will feel smoother than stock **[engine]**.

### Hue families and ramps (palette 0, aggregate)

208 of 256 slots are saturated (S ≥ 0.15); 43 are exact gray. Saturated hue
bins (30° each) **[data, palette_hue_families.csv]**: red 113 (54% — this
bin absorbs the browns), orange 33, yellow 20, yellow-green 16, blue 21,
magenta 5, and **zero** in green, green-cyan, cyan, azure, violet, rose.
The palette is warm-dominant with a single cool family (blue) and its greens
are yellow-shifted (olive) rather than true green. Art direction consequence:
anything needing cyan/teal/true-green cannot be expressed; the closest
available families are olive and blue **[engine]**.

Ramp structure **[data, palette_ramps.csv / palette_ramp_detail.csv]**:
greedy detection (contiguous run ≥4, hue spread ≤40° or near-gray, luminance
strictly monotonic) finds 17 ramps covering 243/256 slots (94.9%), longest
32. Every ramp *darkens* with increasing index. The layout is a set of
authored shading ramps — three 32-step ramps (indices 16–47 mean hue 0°,
48–79 hue 27°, 80–111 gray), 24-step red (168–191), 16-step green-olive
(112–127, hue 111°), blue (192–207, hue 240°), etc. This is the mechanism
that makes COLORMAP shading possible: darkening = walk down the same ramp
**[engine]**. The 13 slots outside ramps are the special/duplicate colours
(including the extra blacks/whites).

## 6. COLORMAP: 34 maps — 32 light levels, invuln, and a dead map

Structure **[data, colormap_maps.csv / colormap_special.csv]**: 8,704 bytes =
**34 maps × 256 index→index entries**, identical in all four IWADs.

- **Maps 0–31, light diminishing.** Map 0 is near-identity (249/256 slots
  map to themselves; the 7 exceptions are the duplicate palette slots
  canonicalised). Mean output luminance falls monotonically — zero
  violations — from ratio 1.000 (map 0) through 0.539 (map 15) to 0.027
  (map 31). Steps are small at the bright end (0.984, 0.952, 0.913…) and
  proportionally larger at the dark end: a gamma-like curve baked into
  tables. Colour resolution collapses as it darkens: distinct outputs
  249 → 98 (map 15) → 33 (map 24) → **3 (map 31)**, where 144/256 inputs
  map to index 0 (black) and 249/256 outputs are grayscale-or-black. Deep
  shadow is effectively 3-level monochrome **[data]**. No input ever
  brightens beyond a rounding slot or two (≤5 slots/map).
- **Map 32, invulnerability.** All 256 outputs are grayscale, only 39
  distinct, and output luminance correlates **−0.995** with input luminance:
  a near-perfect luminance inversion to gray. Bright things go dark, dark
  things glow — the classic inverted-world effect is one table lookup
  **[data]**.
- **Map 33 is dead**: every entry is index 0 (1 distinct output, mean
  luminance 0). It is padding/unused in stock data — a renderer must not
  assume all 34 maps are meaningful, and selecting map 33 renders black
  **[data + engine]**.

Engine implication: lighting is 32 quantised levels selected per surface/
sprite (sector light + distance falloff in stock behaviour), applied as
index remapping *before* palette lookup. A clean-room renderer wanting the
stock look should quantise light to 32 steps and remap through equivalent
ramps rather than doing smooth RGB dimming — smooth dimming preserves hue
and colour count in shadow, stock does not **[engine]**.

## 7. Fuzz and translucency implications

- **No translucency in the assets.** Picture posts are binary opaque/
  transparent (§4), there is no alpha, and no `TRANMAP` lump exists in any
  of the 12 vault WADs **[data, scope.csv]**. Any see-through effect must be
  synthesised by the renderer; it cannot be read from the data.
- **Fuzz (partial invisibility)** therefore has to be a framebuffer effect:
  draw a scattered subset of the sprite's opaque pixels using already-drawn
  background pixels offset by a few rows, so the silhouette shimmers without
  blending **[engine — behavioural spec]**. The asset-side facts that shape
  it: median sprite is 51% opaque in its box, so fuzz sampling has plenty of
  silhouette to work with; and because shading is index-based, fuzzed pixels
  bypass COLORMAP (they copy final framebuffer indices), which is why the
  effect reads as "distorted background" rather than "dim sprite".
- **Invulnerability** is the opposite trick: fully opaque, but COLORMAP 32
  inverts luminance to gray (§6). Together fuzz + invuln + palette shifts
  are the entire stock effects vocabulary — all three are table/palette
  tricks costing ~zero per-pixel arithmetic, which is the design lesson for
  a software renderer on weak hardware **[engine]**.
- If translucency is wanted in a Sovereign renderer, it is an *extension*:
  it needs a new lump/format decision (TRANMAP-style 256×256 table = 64 KB,
  or true alpha), and stock assets will not exercise it. Flagged as a
  decision, not assumed.

## 8. CSV index

| file | contents |
|---|---|
| `scope.csv` | per-WAD presence of S_/SS_ namespaces, PLAYPAL, COLORMAP, TRANMAP |
| `sprites_summary.csv` | counts, rotations, mirroring, completeness, size buckets |
| `sprite_prefixes.csv` | per-prefix lump/frame/rotation inventory (names only) |
| `sprite_frames.csv` | per prefix×frame rotation set + completeness category |
| `sprite_size_distributions.csv` | width/height/offset/coverage/bytes percentiles |
| `sprite_offset_groups.csv` | negative-offset (HUD) vs normal vs top>height groups |
| `sprite_palette_index_usage.csv` | aggregate index-usage breadth per WAD |
| `cross_wad_sprites.csv` | name/header/post/pixel-index agreement between IWADs |
| `playpal_summary.csv` | palette count, distinct colours, luminance/saturation stats |
| `playpal_shifts.csv` | per-palette mean ΔRGB vs palette 0 (damage/pickup/radsuit) |
| `palette_hue_families.csv` | 12-bin hue histogram of saturated slots |
| `palette_ramps.csv` + `palette_ramp_detail.csv` | detected shading ramps: ranges, hue, direction |
| `colormap_maps.csv` | per-map identity/distinct-output/luminance-ratio stats |
| `colormap_special.csv` | invuln (32) and dead map (33) characterisation |

No decoded samples were produced; nothing in this directory contains WAD
payload. Script: `analyze_sprites_palette.py` (vault path overridable).
