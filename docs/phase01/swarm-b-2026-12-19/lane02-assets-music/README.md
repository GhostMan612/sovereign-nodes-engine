# Lane B2 — SVUL expansion + original music (swarm-b, 19 Dec 2026)

Base: PR #11 `0d7dac1`, suite 453/453 (integrator-stated; not rerun
in this lane — no repo code touched). Everything original and
procedural: art drawn from scratch in palette-index space against
the lane05 SVUL palette ramps, music composed from authored tables
in the generator. No commercial payload, no traced art, no sampled
or transcribed music. Generated `.wad`/`.mid`/PNG payload is
git-ignored (`out/`); the generator is the source of truth.

## Rerun / validate

```
python3 generate_svul_expansion.py   # ~20 s (COLORMAP nearest-index)
python3 validate_svul_expansion.py   # independent parser, exit 0
```

`out/svul-expansion.wad`: 110,279 B, 37 lumps, sha256
`4d3619cbb04c9e9eca669123540fe5142ef780a82cbfd1301b01e95902b2178a`
(deterministic across reruns). Validator: **7,476 pass, 0 fail**.
PLAYPAL/COLORMAP byte-identical to lane05's set (verified by
regenerating lane05 in-lane: PLAYPAL sha256 `a855b1b9…ad6a5d`,
COLORMAP `6e4b8ed5…4711e4`, lane05 WAD hash reproduced
`f551b03d…cfdc`).

**Merge order:** load after lane05 `svul-sample.wad`. This PWAD has
its own PNAMES/TEXTURE1 (engine `Graphics` merge keeps each file's
PNAMES with its TEXTURE1) and does not duplicate SVULA0/SVULB0.
`Graphics.sprite` scans merged lumps backwards, so SVULA1–A8 exact
rotations win over lane05 SVULA0 rotation-0; frame B/C/D fall back
to rotation 0 as designed.

## Assets

| Lump | Kind | Notes |
|---|---|---|
| SVULP004 / SVULDOOR | patch/texture 64×128 | ribbed door slab, node diamond, amber sill |
| SVULP005/006 | patch 64×64 | switch plate off (amber, lever down) / on (node, lever up) |
| SVULSW1A / SVULSW1B | texture 64×128 | switch pair on dark basalt SVULP012; differ only in plate band (validator) |
| SVULP007–009 / SVULANM1–3 | patch 64×16 / texture | animated conduit, node pulse travels +x; frames pairwise distinct, diff confined to conduit band |
| SVULP010/011 / SVULSKY1 | patch / texture 256×128 | aurora sky, two star/ridge slices alternating, period-64 aurora |
| SVULP013 / SVULHUD1 | patch/texture 64×32 | HUD bar plate, node pips, blood-red meter |
| SVULFL02 / SVULFL03 | flat 64×64 | ceiling panel + node cross / hazard chevron floor |
| SVULC0 / SVULD0 | sprite 48×72 | obelisk pulse frames C (peak) / D (decay), completing A–D |
| SVULA1–SVULA8 | sprite 48×72 | frame-A rotations: lit bevel + rune column move around shaft; pairwise distinct |
| ANIMATED | lump 24 B | Boom format: SVULANM1..3 texture seq @ 8 tics/frame + 0xFF |
| SWITCHES | lump 40 B | Boom format: SVULSW1A→SVULSW1B episode 1 + zero terminator |
| D_SVUL01/02/03 | music | original MIDI loops, see MUSIC-SPEC.md |

Laws honoured (validator-enforced): 8-char uppercase names, masked=0,
pow2 texture widths, transparency = absent posts only, index 248/255
never used, flats exactly 4096 B, feet-anchor sprite offsets
(24/72), sprite height ≤254, no duplicate lumps.

## Gaps closed vs lane05/R2 — and honest limits

Closed as data: switch partner + SWITCHES, animated sequence +
ANIMATED, sprite frames C/D, rotations 1–8, sky/door/HUD/second
flats, original music (lane05 had no audio).

Still open / untested:

- **ANIMATED/SWITCHES not parsed by this engine** (grep-verified at
  `0d7dac1`: no parser; OP1 doc says last-lump-wins, not merged).
  Lumps follow the documented Boom layout and are structure-checked
  by the validator, but sequencing in-engine is unproven. A future
  parser must also decide the SWITCHES episode byte semantics
  (shipped as 1) and merged-vs-replace behaviour across PWADs.
- **Frame A–D cycling not wired for SVUL**: `Renderer.ANIMATED_PREFIX`
  does not contain `"SVUL"`. Integrator change is one line (add
  `"SVUL"` to that set in `Renderer.kt`); not in this patch, so the
  obelisk still draws frame A (now with rotations) until then.
  Tic-0 frame A keeps golden renders unchanged by that set's design.
- **Rotations B/C/D** do not exist (rotation 0 only); renderer
  fallback covers them. Walk/attack/pain set: still none — static
  decoration, thing 3113 allocation remains integrator/Glenn gate.
- **SVULSW01** (lane05) remains unpaired legacy; SVULSW1A/B is the
  self-contained pair (SVULSW02 would have needed a cross-PWAD
  PNAMES reference to lane05's basalt). Recommend deprecating
  SVULSW01 at production bake.
- **In-engine render untested for this expansion** (no SvulProof
  hash update in this lane; proof is pinned to the lane05 set).
  Contact sheet is generator-side preview only. Android/device
  render untested, as with all of PR #11.
- **Production-bake palette** decision (Q25 adopted default: own
  PLAYPAL) unchanged; this set ships the same palette, so no new
  colour-shift risk if merged after lane05.
- Music: not auditioned through `SimpleFmVoiceBank`/device
  MediaPlayer in this lane; see MUSIC-SPEC.md limits.
