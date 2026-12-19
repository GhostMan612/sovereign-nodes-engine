#!/bin/bash
# MegaDooM multi-pack bake (Round 4): laptop/WSL only. Bakes every
# pack in a spec file into personal assets as a baked catalog:
#   app-android/src/personal/assets/megadoom-catalog.json
#   app-android/src/personal/assets/packs/<id>/pack-manifest.json
#   app-android/src/personal/assets/packs/<id>/00-iwad.wad, ...
# Usage: scripts/bake-megadoom.sh <spec-file>
# Spec (one pack per line; first line = default/campaign):
#   <id> | <TITLE> | <iwad> [pwad...] [| bake-pack options...]
#   ultradoom-campaign | ULTRADOOM CAMPAIGN | ~/wads/doom.wad | --map E1M1
#   baked-megawad | BAKED MEGAWAD | ~/wads/doom2.wad ~/wads/mega.wad | --map MAP01
# Each pack is baked by scripts/bake-pack.sh (attract recorded +
# replay-gated per pack, hashes in its manifest), then
# scripts/megadoom_catalog.py hash-verifies every baked file and
# assembles the catalog. Staging-then-swap: personal assets are
# replaced only after ALL packs bake and verify, so a failed pack
# never leaves a half-baked catalog. Baked-in only: no runtime
# BYO/import/SAF; pack bytes are git-ignored, never commit or
# share the baked APK. Requires python3 (catalog assembler).
#
# Spec text is DATA, never shell code (lane09 fix): the spec is
# parsed ONCE, by megadoom_catalog.py, which validates ids,
# titles, WAD paths and every option value, expands a leading
# ~/ in paths, and emits a NUL-delimited argv plan (`plan`).
# This script only reads that plan into bash arrays -- there is
# no eval and no shell re-parsing of spec fields, so a hostile
# spec value cannot execute. Quote paths containing spaces in
# the spec (shlex grammar in the catalog tool).
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
SPEC=${1:-}
[ -n "$SPEC" ] && [ -f "$SPEC" ] || {
  echo "usage: bake-megadoom.sh <spec-file>" >&2; exit 1; }
# Resolve the spec before cd: a relative spec path is relative
# to the caller's cwd, not the repo root.
SPEC=$(cd "$(dirname "$SPEC")" && pwd)/$(basename "$SPEC")
cd "$ROOT"
command -v python3 >/dev/null || {
  echo "python3 not found: catalog assembler needs it" >&2; exit 1; }
# Validate the whole spec and capture the argv plan before
# baking any pack bytes: a hostile or duplicate entry aborts
# with nothing touched. Plan goes to a file (not a process
# substitution) so a validator failure is a hard stop here.
ASSETS=app-android/src/personal/assets
STAGE=$(mktemp -d "$ROOT/.bake-megadoom-staging.XXXXXX")
trap 'rm -rf "$STAGE"' EXIT
mkdir -p "$STAGE/packs"
python3 scripts/megadoom_catalog.py plan "$SPEC" > "$STAGE/plan.nul"
IDS=$(python3 scripts/megadoom_catalog.py check-spec "$SPEC")
echo "MegaDooM bake: packs: $(echo "$IDS" | tr '\n' ' ')"
# Per-pack bake into staging, argv straight from the plan:
# id, wad-count, wad..., option-count, option... (NUL-delimited).
while IFS= read -r -d '' ID; do
  IFS= read -r -d '' NWADS
  WAD_ARR=()
  for ((i = 0; i < NWADS; i++)); do
    IFS= read -r -d '' FIELD; WAD_ARR+=("$FIELD")
  done
  IFS= read -r -d '' NOPTS
  OPT_ARR=()
  for ((i = 0; i < NOPTS; i++)); do
    IFS= read -r -d '' FIELD; OPT_ARR+=("$FIELD")
  done
  echo "== baking $ID =="
  scripts/bake-pack.sh "${WAD_ARR[@]}" \
    ${OPT_ARR[@]+"${OPT_ARR[@]}"} --pack "$ID" --out "$STAGE/packs/$ID"
done < "$STAGE/plan.nul"
# Assemble + hash-verify the catalog against staging, then verify
# the staged tree exactly as the build gate will.
python3 scripts/megadoom_catalog.py assemble "$SPEC" "$STAGE/packs" \
  "$STAGE/megadoom-catalog.json"
python3 scripts/megadoom_catalog.py verify "$STAGE"
# Swap into personal assets: clear the previous bake (single-pack
# root files and any old catalog/packs) only now that the new
# catalog is proven. README/template in assets are kept.
mkdir -p "$ASSETS"
rm -f "$ASSETS"/*.wad "$ASSETS"/*.sntc "$ASSETS"/music-*.ogg \
  "$ASSETS/pack-manifest.json" "$ASSETS/megadoom-catalog.json"
rm -rf "$ASSETS/packs"
cp -a "$STAGE/packs" "$ASSETS/packs"
cp "$STAGE/megadoom-catalog.json" "$ASSETS/megadoom-catalog.json"
python3 scripts/megadoom_catalog.py verify "$ASSETS"
echo "Baked MegaDooM catalog into $ASSETS (packs: $(echo "$IDS" | tr '\n' ' ')). Never commit these files."
