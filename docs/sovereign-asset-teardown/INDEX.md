# Sovereign Asset Teardown — Index

Aggregate evidence only: counts, names, sizes, structures from Glenn's private
wad-vault WADs + psxtcmus.pk3. No commercial payload in this tree; decoded
samples stay vault-only chmod 600. Purpose: know exactly how Doom/ID24 assets
are built so Sovereign Nodes original bitmaps/textures/sprites/music achieve
the look and feel.

## Teams
- [Textures & flats](textures/TEXTURES-FLATS.md) — TEXTURE/PNAMES composition,
  patch column/post, sizes, animation/switches/sky, merged-namespace rule.
- [Sprites & palette](sprites-palette/SPRITES-PALETTE.md) — frames/rotations/
  mirroring/offsets, PLAYPAL shifts, COLORMAP diminishing/invuln, fuzz.
- [HUD & graphics](hud-graphics/HUD-GRAPHICS.md) — picture format, STBAR
  composition, face tiers, fonts (no big letter font), SBARDEF JSON.
- [Audio assets](audio/AUDIO-ASSETS.md) — MUS/MIDI structure, GENMIDI banks,
  DMX SFX rates, Hodges 37 OGG catalog (no loop points).
- [Legacy ID24 assets](legacy-id24/LEGACY-ID24-ASSETS.md) — id1 split anatomy,
  editor 3007-3014, weapons, skies, widescreen 426x200, supply list.
- [Custom pipeline spec](pipeline/PIPELINE-SPEC.md) — authoring workflow,
  quantization, validators/converters, Sovereign art bible, original sample
  proof (texture/flat/sprite built from scratch, round-trip exact, rendered).

## Headline laws for custom Sovereign art
1. Author in palette families: PLAYPAL is red/brown/gray-heavy, blue only cool
   family, greens olive, no true cyan/violet. Teal quantizes to green.
2. No alpha: transparency is post gaps / composite coverage; glow = speckle.
   Index 248 checker magenta banned; index 255 unused by sprites.
3. Textures are compositions: 64x128 dominant, signed patch origins, clip all
   sides, masked flag always 0, tall patches need relative-topDelta decode.
4. PWAD TEXTURE/PNAMES are full replacements resolving against IWAD beneath —
   engine/converter must emit merged namespace (last-lump-wins today).
5. Sprites: omni rotation-0 or full 1-8, ~24.5% mirrored pairs mandatory,
   feet-anchor offsets (top/height ~0.94), never clamp negative HUD offsets.
6. Flats always 64x64 raw 4096 B, wrap both axes; F_SKY1 sentinel.
7. HUD composed from STBAR + blitted digits/face/keys; text is pre-rendered
   word pictures + one small uppercase font; SBARDEF is JSON (ID24).
8. Music compose MIDI (engine parses MUS+MIDI); classic metal vs Hodges
   ambience decks; Hodges OGGs have no loop points. SFX DMX 11025 Hz classic,
   22050 custom default.
9. ID24 scale: arbitrary texture sizes to 1024, widescreen presentation,
   ANIMATED/SWITCHES as data, editor numbers + DEHEXTRA tables.
10. Validators before bake: 8-char names, offsets, animation pairs SW1/SW2,
    palette-index audit, merged TEXTURE1 completeness.

Sample proof: pipeline/sample/ original SVPANEL/SVFLOR01/SVLMA0, PWAD
round-trip exact, proof-room render. In-engine render still needs JDK leg.
