# Baked pack (laptop only, git-ignored)

Multi-WAD (Op1): run `scripts/bake-pack.sh <iwad> [pwad...]` from
repo root. It records the attract against the merged pack and writes
`00-iwad.wad`, `01-pwad.wad`, ... (load order, later lumps win),
`attract.sntc`, and `pack-manifest.json` (v2 roles) here, clearing
any previous bake first. Single-WAD demo: `scripts/bake-demo-pack.sh
<wad>` (v1 manifest, still loads). Never commit these files or the
baked APK. Personal flavor build fails closed without a complete,
hash-exact pack; there is no runtime picker/BYO.
