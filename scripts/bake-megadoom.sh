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
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT"
SPEC=${1:-}
[ -n "$SPEC" ] && [ -f "$SPEC" ] || {
  echo "usage: bake-megadoom.sh <spec-file>" >&2; exit 1; }
command -v python3 >/dev/null || {
  echo "python3 not found: catalog assembler needs it" >&2; exit 1; }
# Validate the whole spec (ids/titles/options) before baking any
# pack bytes: a hostile or duplicate id aborts with nothing touched.
IDS=$(python3 scripts/megadoom_catalog.py check-spec "$SPEC")
echo "MegaDooM bake: packs: $(echo "$IDS" | tr '\n' ' ')"
ASSETS=app-android/src/personal/assets
STAGE=$(mktemp -d "$ROOT/.bake-megadoom-staging.XXXXXX")
trap 'rm -rf "$STAGE"' EXIT
mkdir -p "$STAGE/packs"
# Per-pack bake into staging. Spec fields are re-read here with the
# same grammar megadoom_catalog.py validated (id | title | wads |
# options); wad paths/options are word-split like a shell line, so
# quote paths containing spaces in the spec.
while IFS= read -r LINE; do
  case "$LINE" in ''|'#'*) continue;; esac
  ID=$(printf '%s' "$LINE" | cut -d'|' -f1 | tr -d '[:space:]')
  WADS=$(printf '%s' "$LINE" | cut -d'|' -f3)
  OPTS=$(printf '%s' "$LINE" | cut -d'|' -f4)
  echo "== baking $ID =="
  # shellcheck disable=SC2086 # spec word-splitting is the grammar
  eval "set -- $WADS"
  # shellcheck disable=SC2086
  eval "set -- \"\$@\" $OPTS"
  scripts/bake-pack.sh "$@" --pack "$ID" --out "$STAGE/packs/$ID"
done <<EOF
$(grep -v '^[[:space:]]*#' "$SPEC" | grep -v '^[[:space:]]*$')
EOF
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
