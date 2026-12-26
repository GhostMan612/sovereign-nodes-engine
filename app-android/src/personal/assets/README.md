# Baked pack (laptop only, git-ignored)

Multi-WAD (Op1): run `scripts/bake-pack.sh <iwad> [pwad...]` from
repo root. It records the attract against the merged pack and writes
`00-iwad.wad`, `01-pwad.wad`, ... (load order, later lumps win),
`attract.sntc`, and `pack-manifest.json` (v2 roles) here, clearing
any previous bake first. Single-WAD demo: `scripts/bake-demo-pack.sh
<wad>` (v1 manifest, still loads). Never commit these files or the
baked APK. Personal flavor build fails closed without a complete,
hash-exact pack; there is no runtime picker/BYO.

Hodges Deck A (round 2): add `--music-dir <dir>` with `D_PSX*.ogg`
tracks; they bake as `music-<lump>.ogg` (role `music`, hash-verified)
and play through Android MediaPlayer under the dual-deck crossfade.
No music dir = legacy classic-only music. OGG payload is personal
bake only — never commit, never share the baked APK.

MegaDooM multi-pack (Round 4): `scripts/bake-megadoom.sh <spec>`
bakes several packs into a baked catalog here —
`megadoom-catalog.json` (each pack's manifest embedded) plus
`packs/<id>/` per pack (its own `pack-manifest.json`, WADs,
attract, music). Spec format: `scripts/megadoom-spec.template.txt`.
First spec line is the default (campaign) pack; the in-game
MEGADOOM menu row selects among baked entries only. A catalog
bake clears any single-pack root files (and vice versa the
catalog is authoritative at boot/build-gate when present).
Still baked-in only: no BYO/import/SAF, failure is fatal, never
a picker. Never commit catalog/pack files or the baked APK.
