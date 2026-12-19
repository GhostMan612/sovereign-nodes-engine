# Lane 05 — Original Sovereign / UltraDooM sample assets

Spec source: `~/workspace/sovereign-asset-teardown/INDEX.md` +
`pipeline/PIPELINE-SPEC.md` + `textures/TEXTURES-FLATS.md` (read-only).
Everything here is drawn procedurally from scratch in palette-index space —
no commercial payload, no traced art, no copied palette. PLAYPAL/COLORMAP
are generated from original ramps (slate/bone/brown/rust/blood/node-green/
deep-blue/olive/amber). Distinct from the prior pipeline sample
(SVPANEL/SVFLOR01/SVLMA0); this set is the `SVUL` family.

## Assets (`out/svul-sample.wad`, 41,802 B, 16 lumps)
sha256 `f551b03daa84bfcb0e049329e9ca5adf535c99197bcec7d5215f767659b1cfdc`
(deterministic: identical across reruns)

| Lump | Kind | Size | Notes |
|---|---|---|---|
| PLAYPAL | palette | 14×256 RGB | normal + damage/pickup/radsuit shifts, generated |
| COLORMAP | colormap | 34×256 | 32 light levels by index remap + invuln + identity |
| SVULP001 | patch | 64×128 | basalt block wall, wraps X, cov 1.000, 15 indices |
| SVULP002 | patch | 64×16 | amber conduit/hazard trim, period-16, cov 1.000 |
| SVULP003 | patch | 64×128 | masked grate, real post-gap transparency, cov 0.224 |
| SVULWALL | texture | 128×128 | 4 patches (2× basalt + 2× trim @y112), cov 1.000 |
| SVULGRT1 | texture | 64×128 | grate midtexture, cov 0.224 |
| SVULSW01 | texture | 64×128 | basalt + trim band @y48 (switch-height sample) |
| SVULFL01 | flat | 64×64 / 4096 B | node-diamond floor, period-32 both axes |
| SVULA0 / SVULB0 | sprite | 48×72, off 24/72 | node-obelisk sentry, rot 0, dim/pulse frames, speckle halo (no alpha) |

Laws honoured: 8-char uppercase names, masked=0, transparency = absent
posts only, index 248/255 never used, flat exactly 4096 B, feet-anchor
sprite offsets (top = height), sprite height ≤254, pow2 texture widths.

## Rerun / validate
```
python3 generate_assets.py    # writes out/ incl. proof-room.png, contact-sheet.png, manifest.json
python3 validate_assets.py    # independent parser, 697 checks, exit 0
```
Proof render is drawn **only from decoded lumps** (own decoder, exact
picture/texture semantics, COLORMAP light levels applied) — not from the
source surfaces. Round-trip: all 6 picture/flat lumps decode pixel-exact
to the authored indices; all 3 textures decode == composite (manifest).

## Gaps / honest limits
- **Not rendered in-engine.** No JDK leg run here; proof is the own-renderer
  room. In-engine check still needs FrameExport / device.
- **Merged-namespace law:** this PWAD ships its own PNAMES/TEXTURE1
  (3 textures). Loaded over a stock IWAD/Freedoom under last-lump-wins it
  would replace the whole texture table — production bake must emit a
  merged PNAMES/TEXTURE1 or a complete standalone set (spec §0.1/§8.1).
- **Own palette:** indices are authored for the shipped PLAYPAL. If the
  engine/IWAD palette wins instead, colours shift; quantize-to-target or
  ship-palette decision is still open (spec §2).
- **Sprite prefix `SVUL` is not registered** in the engine's hardcoded
  prefix table, and only frame A/B rotation 0 exist (no 1–8 rotations,
  no walk/attack/pain set) — static-decoration proof only.
- `SVULSW01` has no `SVULSW02` partner and no ANIMATED/SWITCHES lumps;
  switch/animation sequencing is unproven here.
- No HUD/font/audio assets in this lane; floor diamonds read faintly at
  grazing angle in the proof room (contact sheet shows the flat clearly).
