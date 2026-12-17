# Sovereign Nodes — Custom Asset Pipeline Spec (Team F)

Authoring original bitmaps/textures/sprites/music/SFX with Doom look/feel for the
pure-Kotlin Doom/ID24 engine. Everything here is format knowledge + this engine's
actual loader expectations (read 16 Dec 2026, PR #11 branch
`feat/phase01-m0-kotlin-doom-scaffold` @ `4f35ef7`, checked out, read-only) +
a working original sample proof in `sample/`. No copied art anywhere: the sample
is drawn from scratch in `sample/build_sample.py`.

## 0. Engine ground truth (what the loader actually does)

| Area | File | Expectation that shapes authoring |
|---|---|---|
| WAD | `wad/WadParser.kt`, `wad/Wad.kt` | PWAD/IWAD, 16-byte directory, 8-char NUL-padded uppercase names. `WadParser.merge(iwad, pwads…)`; **last lump wins by name**. Namespaces: `S_/SS_`=sprites, `F_/FF_`=flats, `P_/PP_`=patches, `TX_`=textures. |
| Palette | `wad/Graphics.kt` | `PLAYPAL` = up to 14 palettes × 256 RGB; palette 0 is the working palette, 1–8 damage-red ramp, 9–12 pickup gold, 13 radsuit green (documented roles). Missing/short → grayscale fallback, not a crash. |
| Colormap | `wad/Graphics.kt` | `COLORMAP` = 34 maps × 256 indices (32 light levels + invulnerability + …). ID24 sector tint = named 256-byte colormap lump. Light diminishing is COLORMAP-index remapping, **not** RGB darkening — art must survive index remapping (see §2). |
| Textures | `wad/Graphics.kt:decodeTexture` | `PNAMES` (i32 count + name8s) + `TEXTURE1`/`TEXTURE2`: i32 count, i32 offsets; entry = name8, masked i32, **width i16 @+12, height i16 @+14**, column-directory i32, **patchcount i16 @+20**, then 10-byte patches (originX, originY, patchIndex, stepdir, colormap — last two ignored). Patches blit in order, transparent pixels skipped, clipped to texture bounds. Width/height must be 1..4096. |
| Pictures | `wad/Graphics.kt:decodePicture` | Patch/sprite format: i16 width, height, leftOffset, topOffset; u32 column offsets; per column, posts of `topdelta u8, length u8, pad, pixels[length], pad`, terminated by `0xFF`. Guard: >height+2 posts/column stops decoding that column. |
| Flats | `wad/Graphics.kt:flatOrNull` | 4096-byte lump in flats namespace (or any 4096-byte lump) = 64×64 raw row-major indices. ID24: square raw lumps of other sizes keep their size; any texture resolves as a flat and vice-versa (texture/flat interchange); picture lumps resolve as flats too. |
| Sprites | `wad/Graphics.kt:sprite`, `render/Renderer.kt` | Name `XXXX<frame><rotation>` (+ optional second frame/rotation pair = mirrored). Rotation 0 = all angles; renderer computes rotation 1–8 from thing angle vs camera, frame **'A' only** for static things. Drawn standing on sector floor: `left = centerX − leftOffset·scale`, `top = horizon − (floorZ + topOffset − eyeZ)·scale`, eye height 41. |
| Walls/pegging | `render/Renderer.kt` | Upper/lower/middle textures, `upperUnpegged`/`lowerUnpegged` anchor rules, sidedef x/y offsets added to UV. Masked mid-textures + sprites sorted far-to-near. `F_SKY1` sky semantics, SKYDEFS/fire-sky supported. |
| Missing art | `Graphics.Surface.checker` | Magenta (index **248**)/black 8px checker — loud by design. Never use index 248 in real art. |
| HUD/fonts | `game/Hud.kt` | SBARDEF element tree (ID24), virtual 320×200; font glyphs from WAD patches (`<stem><digit>`) when present, else original built-in 3×5 TinyFont. |
| Music | `audio/Music.kt` | **Both MUS and Standard MIDI (SMF)** parse. MUS: `MUS\x1A` header, 140 delays/sec, channels 0–14 + 15 percussion. MIDI: `MThd`/`MTrk`, channel 10 drums remapped internally. Voice banks: designed SimpleFM (original parameters) or OPL+`GENMIDI` if present (falls back if absent). Map→lump: `D_E#M#`, Doom II `D_…` table, MUSINFO overrides. |
| SFX | `audio/Audio.kt:DmxSoundParser` | DMX: u16 format=3, u16 sample rate (**4000–48000 accepted**), u32 count, unsigned 8-bit mono centered at 128. Missing lumps are silent, never fatal. Output mix 44100 Hz. |
| Headless proof | `tools-wad/…/FrameExport.kt` | `tools-wad render <wad> <map> <x> <y> <angle> <out.png>` — deterministic indexed framebuffer → PNG via palette. Needs JDK 21 + Gradle; **no Java on this VM**, so the sample proof used an own renderer over exact-semantics decoders (§9). |

### Engine gaps the pipeline must design around (verified, not assumed)

1. **`TEXTURE1`/`PNAMES` do not merge.** Last-lump-wins means a PWAD shipping its
   own `TEXTURE1` *replaces* the IWAD's — every IWAD texture not redeclared
   becomes the magenta checker. Same for `PNAMES`. → The asset compiler must
   emit a **merged** `PNAMES`+`TEXTURE1` (IWAD entries + ours) for any PWAD
   meant to run on a stock IWAD/Freedoom, or the game ships its own complete
   texture set (the Sovereign end-state). This is the single most important
   converter requirement (§8.1).
2. **Sprite prefix table is hardcoded** (`Renderer.SPRITE_PREFIX`, thing-type →
   4-char prefix, incl. ID24 types). A new monster/decoration sprite renders
   only if its prefix is registered there (or via playsim/registry data when
   that lands). New prefixes = engine/registry change, not just art.
3. **Static renderer draws frame A only**; animation frames/rotations beyond
   that are playsim's job. Author full frame sets anyway (§5) — the lump
   naming is the contract.
4. **No `ANIMATED`/`SWITCHES` lump handling found** in engine-core (grep,
   16 Dec). Animated textures/flats and switch pairs need either engine work
   or ID24/Boom-style definitions the engine does read — verify before
   authoring animation sequences; until then, animation = sprite frames +
   scrolling/line specials.
5. **Tall pictures (>254 px columns)** hit the u8 `topdelta`/`length` limits;
   the classic relative-offset post trick is not specially handled and the
   post-count guard (`height+2`) can truncate. Keep sprites/patches ≤254 tall
   (Doom art almost always is) until a tall-post test exists.
6. `TX_START` namespace is parsed but texture lookup goes through
   `TEXTURE1/2` → patches; a bare picture lump *does* resolve as a flat
   (ID24 interchange) but **not** as a wall texture by name. Wall textures
   must be declared in `TEXTURE1`.

## 1. Naming (8-char law)

- Lump names: ≤8 chars, uppercase `A–Z 0–9 _ -`, NUL-padded. No lowercase
  (loader uppercases; author uppercase to avoid collisions).
- Sovereign prefix `SV` for everything original: patches `SVPTCH01`,
  textures `SVPANEL1`, flats `SVFLOR01`, sprites `SVLM`+frame+rotation.
  4-char sprite prefixes must be unique across the whole load order.
- Animation families share a stem + trailing digit (`SVFALL1..4`) so a future
  ANIMATED table and human browsing both work. Switch pairs `SVSW1…/SVSW2…`
  mirror the classic SW1/SW2 convention.
- Music `D_SV…` (≤8: `D_SV01`), SFX `DS…` (`DS_SV…` is 6+; keep `DSSV…`).
- Reserved, never author: `PLAYPAL COLORMAP PNAMES TEXTURE1/2 F_SKY1`,
  namespace markers, map markers, `GENMIDI` (unless shipping an original one).

## 2. Palette quantization (PNG → PLAYPAL indices)

Author in RGB PNG at final pixel size (no scaling after quantization), then
quantize to palette 0 of the target IWAD. The sample quantizes to Freedoom's
palette and stores **indices only** — no palette lump embedded — so it inherits
whatever IWAD loads it. If Sovereign ships its own PLAYPAL, that palette
becomes the quantization target and Freedoom-compat is re-checked by validator.

- **Distance metric:** weighted RGB (`0.30/0.59/0.11`) minimum; optionally
  redmean or Lab for skin/organic work. Cache nearest-index per RGB triple.
- **Dither options (per asset, recorded in manifest):**
  - `none` — default for sprites, flats, HUD, anything with hard edges or
    transparency. Preserves silhouette and tileability.
  - `bayer4` ordered — large smooth wall gradients (sample patch). Ordered
    patterns survive COLORMAP remapping better than error diffusion and tile.
  - `floyd` error diffusion — photographic/organic patches only; **never**
    on tileable flats (breaks wrap), sprites (fringes), or near transparency
    (error must not diffuse into transparent pixels).
- **Reserved/excluded indices:** 248 (checker magenta) always excluded.
  Index 0 (black) is a real color, not transparency — transparency is
  structural (absent posts), never a palette index.
- **Fullbright:** in the classic COLORMAP, a small set of saturated indices
  (bright reds/yellows/greens) remap to themselves at every light level —
  they glow in dark sectors. Use deliberately for emissive cores, eyes,
  status lights; validator should list fullbright indices used per asset so
  a whole wall doesn't accidentally glow. (Exact set depends on the shipped
  COLORMAP — derive it from the lump: indices where all 32 light maps are
  identity. Don't hardcode from memory.)
- **Palette-shift survival:** palettes 1–8 (damage) and 9–12 (pickup) tint
  everything; check key art under palette 4 and 10 — teal/green art goes
  muddy under damage-red, that's expected and fine if silhouettes hold.
- **Hue-family reality:** the Doom/Freedoom palette is red/brown/gray-heavy
  with thin cyan/blue coverage. Sample proof: authored teal `(24,190,178)`
  quantized to saturated **green**. Author *in palette families* (§10), pick
  source colors from a palette swatch sheet, and treat out-of-family hues as
  a deliberate shift, not a surprise.
- **Alpha:** threshold at 50% before quantization; no semi-transparency exists.
  Glows/halos must be sparse checker/speckle posts (sample sprite) or omitted
  — a solid translucent-looking disc quantizes to a solid disc.

## 3. Wall textures: composition, tiling, pegging

- Author **patches** (picture format, may have transparency), compose into
  **textures** via PNAMES/TEXTURE1. One patch may serve many textures
  (sample: `SVPTCH01`+`SVTRIM01` → `SVPANEL1` 64×128 and `SVPANEL2` 128×128).
- Sizes: width power-of-two (64/128/256) so horizontal tiling wraps cleanly;
  height 128 standard (matches 128-unit walls), 72/96/112 for doors/steps
  variants, 16/24/32 for trims. Non-power-of-two widths tile with a visible
  seam rhythm — only on purpose.
- **Tiling:** left/right edges must wrap (draw with wrap-offset copies);
  vertical tiling only required if walls taller than texture height are
  expected — design a horizontal break band (trim/plate line) at the seam.
- **Pegging rules for mappers:** default upper texture anchors to ceiling,
  lower to floor edge; `upperUnpegged` anchors upper to the *back* ceiling
  (door tracks that don't move), `lowerUnpegged` anchors lower to back floor
  (lift faces). Author door/trim textures with the moving edge in mind:
  put the hazard trim at the texture bottom so a rising door reveals it last.
- Masked mid-textures (grates, fences): transparency in the composite is
  preserved; keep ≥1px opaque frame or the sort/clip reads as holes.
- Coverage validator: composite must be ≥98% opaque for solid textures
  (classic set averages ~99%); empty columns = checker streaks in game.

## 4. Flats

- 64×64 raw indices, row-major, no header, between `F_START`/`F_END`.
  Tileable in **both** axes; author with a period divisor of 64 (sample uses
  period-16 diamond plate) or wrap-draw. No transparency, ever.
- Floors read at grazing angles: keep contrast low-frequency, avoid 1px
  noise that shimmers; ceilings darker than floors at same light level.
- ID24 interchange means a flat can go on a wall — don't rely on it for
  authored walls (64×64 stretched on 128 walls looks wrong), do use it for
  trim/step faces where 64×64 is correct.

## 5. Sprites: frames, rotations, offsets

- Name `XXXXFR` (frame letter, rotation digit) or `XXXXFRfr` mirrored pair
  (e.g. `SVLMA2A8` = frame A rotation 2, mirrored for rotation 8).
  Rotation 0 = billboard-all-angles (items, lamps, pickups). Monsters/props
  with facing: rotations 1–8, author 1,2,3,4,5 and mirror 6,7,8 via paired
  names unless asymmetric (weapon side, wounds).
- **Offsets are the contract:** `leftOffset` = pixels from sprite left edge
  to thing center (usually width/2); `topOffset` = pixels from sprite top
  to thing origin at floor (usually full height for floor-standing things;
  sample lamp 36×60, offsets 18/60). Wrong topOffset = floating/sunk sprite.
  Keep offsets identical across all frames/rotations of a thing.
- Frame conventions: A–D walk cycle, E attack, F/G pain/death… follow the
  state table of the thing being authored; validator checks every frame the
  states reference exists with all required rotations.
- Silhouette first: 1–2px dark outline (not pure black — darkest family
  shade), value contrast against mid-gray walls, one saturated accent.
  Test at 320×200 at 128/256/512 units distance — if it doesn't read, redraw
  bigger shapes, not more detail.
- Height budget: player eye 41, standard monster ~56, door 128. Sprite
  pixel height ≈ world height 1:1.

## 6. HUD & fonts

- SBARDEF-driven; author glyph patches `<stem>0..9` (and `% - /` as needed)
  in picture format with consistent baseline/width; digits tabular.
- HUD art at 320×200 virtual resolution, palette indices, no dither.
  Status bar background is a patch; keep the play-view border clean.
- Menu/title/intermission screens: 320×200 pictures (or ID24 widescreen
  variants when supported); text baked only for logos — strings stay data.

## 7. Music & SFX

### Music — compose MIDI, ship MIDI (MUS optional)
- Engine parses SMF MIDI directly (Freedoom precedent) — **author MIDI** in
  any DAW/FL Studio Mobile, export type-1, ≤15 melodic channels + drums on
  channel 10. MUS conversion only if a target port demands it (140 Hz delay
  quantization loses swing; MIDI is strictly better here).
- Voice reality: playback is SimpleFM designed voices or OPL+GENMIDI — thin,
  bright, 2-operator FM. Compose for it: strong bass line, lead with space,
  arpeggios instead of pads, drums as short noise/tonal hits. Test-render
  through both banks (AudioRun prints A/B hashes) before calling a track done.
- Two Sovereign modes:
  - **Classic metal (combat/Operations):** 140–170 BPM, palm-muted chug
    rhythm guitar program, double-kick pattern, minor/phrygian riff, loop
    point at a bar line, 1:30–2:30 loop. Riff-first, no intro that breaks
    looping.
  - **Hodges-style ambience (exploration/horror):** slow, sparse, dissonant
    intervals, low synth drones, distant metallic hits, long silences;
    60–80 BPM or free-time, dynamics via velocity not channel count.
    (Style reference only — all notes original.)
- Loop seamlessly: last bar must harmonically/rhythmically resolve into bar 1;
  no reverb tails baked (there are none — it's FM), no fade-outs.
- Naming/map binding via `D_SV##` + MUSINFO overrides; title/intermission
  lumps named explicitly.

### SFX — record/synth → DMX
- Record WAV 44.1/48 kHz mono, edit tight (trim silence, fade 2–5 ms ends),
  normalize to −1 dBFS peak, then convert to unsigned 8-bit DMX.
- Rates: **22050 Hz** default (engine accepts 4000–48000; 11025 = classic
  crunch for retro voices, 44100 only for long ambience where size is OK).
  8-bit noise floor is the aesthetic — dither on conversion, don't noise-gate
  the tail into chatter.
- Length discipline: weapon/impact 0.1–0.5 s, monster vocal 0.4–1.2 s,
  ambience loops seamless 2–6 s. Priority/singular/pitch-variation are
  `SoundDefinition` data — author variants (`DSSVHT1..3`) instead of relying
  on pitch variation alone.
- Original sources only: voice, foley, synth. No sampled commercial SFX.

## 8. Converters & validators to build

1. **`sv-assetc` (compiler):** folder of PNG/WAV/MIDI + `assets.toml` →
   PWAD. Quantize (§2), encode pictures/flats/DMX, compose textures,
   **merge PNAMES/TEXTURE1 with a base IWAD** (gap §0.1) or emit complete
   standalone set; deterministic output + manifest with hashes.
2. **`sv-assetlint` (validator):** names ≤8/uppercase/unique; texture
   w/h/coverage/patch refs resolve; flat = 4096 B + wrap-seam diff metric;
   sprite frames×rotations complete per state table, offsets consistent,
   height ≤254; fullbright-index report; reserved-index (248) ban;
   animation family sequence gaps; DMX rate/length; MIDI channel/program/
   loop checks; every map-referenced texture/flat/sprite resolves in load
   order (no checker surprises).
3. **Previewer:** contact sheets + proof-room render from decoded lumps
   (sample's own renderer), palette-shift previews (palettes 4/10),
   COLORMAP light-level strip (same art at light 255/160/96/48).
4. **Engine-side asks (Glenn/laptop):** TEXTURE1/PNAMES merge semantics or
   TX-namespace wall textures; sprite prefix registration from data
   (DECORATE/ZScript-lite or registry lump); ANIMATED/SWITCHES support;
   tall-post test; JDK21 headless FrameExport in CI for golden frames.

## 9. Sample proof (`sample/`, original, safe)

Drawn from scratch in code, quantized to Freedoom palette 0, encoded as a
real PWAD, decoded back with exact `Graphics.kt` semantics, rendered in an
own raycast room from the **decoded** surfaces (no JDK on VM for FrameExport).

| Asset | Kind | Size | Dither | Indices | Mean quant err | Round-trip |
|---|---|---|---|---|---|---|
| `SVPTCH01` | patch | 64×128 | bayer4 | 41 | 6.06 | exact |
| `SVTRIM01` | patch | 64×16 | none | 4 | 11.06 | exact |
| `SVPANEL1` / `SVPANEL2` | textures (2 / 4 patches) | 64×128 / 128×128 | — | — | — | composition verified |
| `SVFLOR01` | flat | 64×64 | none | 9 | 4.69 | exact, wraps (2×2 in contact sheet) |
| `SVLMA0` / `SVLMB0` | sprite frames A/B, rot 0, offsets 18/60 | 36×60 | none | 12–13 | 18.3–18.7 | exact |

`sv-sample.wad` = 17,139 B PWAD (`PNAMES, TEXTURE1, P_START…P_END,
F_START…F_END, S_START…S_END`), sha256 in `sample/manifest.json`.
Lessons baked into §2/§5: teal→green palette-family shift; solid halo disc
had to become sparse checker speckle (no alpha); hazard trim period-16 wraps.
To see it in-engine: merge Freedoom + UD01 map + sample with merged
TEXTURE1 (§8.1) once JDK21/FrameExport is available, or rename sprite to a
registered prefix for a static-thing test.

## 10. Sovereign art direction bible

- **Palette families (author inside these):** slate/steel grays (structure),
  bone/tan (organic/old), rust/amber (warning, heat, trim), blood red
  (danger, fullbright accents), node green (Sovereign energy — the diamond),
  deep blue (cold/tech, sparing), void black-brown (shadow). One family
  dominates a space; one accent family marks interactables.
- **Contrast/readability:** walls mid-value, floors darker, ceilings darkest;
  sprites/doors/switches ≥2 value steps from their backdrop; emissive
  fullbright only on things that should glow in the dark. If it reads at
  320×200 in a dark sector (light 96), it reads everywhere.
- **Era pools (per Operation/chapter, don't mix inside a room):**
  1. *Cold Open / techbase* — slate panels, amber trim, node-green accents.
  2. *Old stone / treaty ground* — bone, tan, weathered wood, muted red.
  3. *Flesh/hell* — reds, browns, bone, black; fullbright ember points.
  4. *Void/node space* — near-black, node green, white cores, sparse geometry.
- **Motif:** the node diamond (vertical lozenge, bright core) is the
  Sovereign mark — panels, lamps, pickups, HUD. Repeat it; don't invent a
  second logo language.
- **Detail density:** big shapes, rivets/vents/plates as texture, grain
  sparse (≤1% pixels). Doom art is chunky — 2px minimum feature at final size.
- **Originality rule:** silhouettes, emblems, layouts drawn from scratch or
  from Glenn's own material; classic art is a *format/feel* reference only,
  never a tracing source. Freedoom assets are the compat baseline, not a
  parts bin for Sovereign identity art.
