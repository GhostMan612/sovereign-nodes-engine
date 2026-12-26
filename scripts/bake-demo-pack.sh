#!/bin/bash
# UltraDooM demo bake (WO-D1): laptop/WSL only. Bakes demo.wad +
# recorded attract.sntc + pack-manifest.json into personal assets.
# Usage: scripts/bake-demo-pack.sh <wad> [map] [script]
# No BYO at runtime: pack is baked in, personal build fails closed.
# Prefer scripts/bake-pack.sh (manifest v2, multi-WAD); this v1
# single-WAD path is kept for the plain demo bake only.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT"
WAD=${1:?usage: bake-demo-pack.sh <wad> [map] [script]}
MAP=${2:-E1M1}
SCRIPT=${3:-docs/phase01/scripts/e1m1-complete.txt}
[ -f "$WAD" ] || { echo "WAD not found: $WAD" >&2; exit 1; }
[ -f "$SCRIPT" ] || { echo "script not found: $SCRIPT" >&2; exit 1; }
case "$WAD" in /*) ;; *) WAD="$ROOT/$WAD";; esac
OUT=app-android/src/personal/assets
TMP=$(mktemp -d "${TMPDIR:-$ROOT/.bake-tmp}.XXXXXX" 2>/dev/null || mktemp -d)
trap 'rm -rf "$TMP"' EXIT
printf -v ARGS 'walk %q %q %q %q' "$WAD" "$MAP" "$SCRIPT" "$TMP"
./gradlew :tools-wad:run --args="$ARGS" | tee "$TMP/walk.log"
grep -q "match=true" "$TMP/walk.log"
mkdir -p "$OUT"
# Clear any previous bake (e.g. Op1 00-iwad.wad): stale files are
# unlisted in the v1 manifest and verifyPersonalPack rejects them.
rm -f "$OUT"/*.wad "$OUT"/*.sntc "$OUT/pack-manifest.json"
cp "$WAD" "$OUT/demo.wad"
cp "$TMP/walk.sntc" "$OUT/attract.sntc"
HASH=$(grep -o "replay stateSha256=[0-9a-f]*" "$TMP/walk.log" | cut -d= -f2)
SIZE=$(wc -c < "$OUT/attract.sntc" | tr -d ' ')
TICS=$(( (SIZE - 14) / 5 ))
sha() { if command -v sha256sum >/dev/null; then sha256sum "$1" | cut -d' ' -f1; else shasum -a 256 "$1" | cut -d' ' -f1; fi; }
cat > "$OUT/pack-manifest.json" <<EOF
{
  "pack": "ultradoom-demo",
  "map": "$MAP",
  "skill": 2,
  "seed": 42,
  "attractTics": $TICS,
  "attractFinalHash": "$HASH",
  "files": [
    {"name": "demo.wad", "sha256": "$(sha "$OUT/demo.wad")"},
    {"name": "attract.sntc", "sha256": "$(sha "$OUT/attract.sntc")"}
  ]
}
EOF
echo "Baked $OUT (map=$MAP tics=$TICS hash=$HASH). Never commit these files."
