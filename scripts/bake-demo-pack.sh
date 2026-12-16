#!/bin/bash
# UltraDooM demo bake (WO-D1): laptop only. Bakes demo.wad +
# recorded attract.sntc + pack-manifest.json into personal assets.
# Usage: scripts/bake-demo-pack.sh <wad> [map] [script]
# Default script completes Freedoom E1M1 (skill 2, seed 42).
# Official WAD: same command with Glenn's WAD; outputs stay local.
set -euo pipefail
WAD=${1:?usage: bake-demo-pack.sh <wad> [map] [script]}
MAP=${2:-E1M1}
SCRIPT=${3:-docs/phase01/scripts/e1m1-complete.txt}
OUT=app-android/src/personal/assets
TMP=$(mktemp -d)
./gradlew :tools-wad:run --args="walk $WAD $MAP $SCRIPT $TMP" | tee "$TMP/walk.log"
grep -q "match=true" "$TMP/walk.log"
mkdir -p "$OUT"
cp "$WAD" "$OUT/demo.wad"
cp "$TMP/walk.sntc" "$OUT/attract.sntc"
HASH=$(grep -o "replay stateSha256=[0-9a-f]*" "$TMP/walk.log" | cut -d= -f2)
TICS=$(( ($(stat -c%s "$OUT/attract.sntc") - 14) / 5 ))
sha() { sha256sum "$1" | cut -d' ' -f1; }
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
