#!/bin/bash
# UltraDooM multi-WAD pack bake (Op1): laptop/WSL only. Bakes
# IWAD + PWADs (load order, later lumps win) + recorded attract.sntc
# + pack-manifest.json (v2, explicit roles) into personal assets.
# Usage: scripts/bake-pack.sh <iwad> [pwad...] [--map E1M1]
#          [--script docs/phase01/scripts/e1m1-complete.txt]
#          [--pack ultradoom-op1] [--skill 2] [--seed 42]
# No BYO at runtime: pack is baked in, personal build fails closed.
# Pack bytes are git-ignored; never commit or share the baked APK.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT"
MAP=E1M1
SCRIPT=docs/phase01/scripts/e1m1-complete.txt
PACK=ultradoom-pack
SKILL=2
SEED=42
WADS=()
while [ $# -gt 0 ]; do
  case "$1" in
    --map) MAP=$2; shift 2;;
    --script) SCRIPT=$2; shift 2;;
    --pack) PACK=$2; shift 2;;
    --skill) SKILL=$2; shift 2;;
    --seed) SEED=$2; shift 2;;
    --) shift; while [ $# -gt 0 ]; do WADS+=("$1"); shift; done;;
    -*) echo "unknown option: $1" >&2; exit 1;;
    *) WADS+=("$1"); shift;;
  esac
done
[ ${#WADS[@]} -ge 1 ] || {
  echo "usage: bake-pack.sh <iwad> [pwad...] [--map E1M1] [--script f] [--pack name]" >&2
  exit 1
}
[ -f "$SCRIPT" ] || { echo "script not found: $SCRIPT" >&2; exit 1; }
ABS=()
for w in "${WADS[@]}"; do
  [ -f "$w" ] || { echo "WAD not found: $w" >&2; exit 1; }
  case "$w" in /*) ABS+=("$w");; *) ABS+=("$ROOT/$w");; esac
done
# IWAD magic gate on the first file; PWAD magic mismatch is a
# runtime warning (old mods), not a bake failure.
MAGIC=$(head -c 4 "${ABS[0]}")
[ "$MAGIC" = "IWAD" ] || { echo "first file is not an IWAD (magic=$MAGIC): ${ABS[0]}" >&2; exit 1; }
OUT=app-android/src/personal/assets
TMP=$(mktemp -d "${TMPDIR:-$ROOT/.bake-tmp}.XXXXXX" 2>/dev/null || mktemp -d)
trap 'rm -rf "$TMP"' EXIT
# Attract is recorded against the MERGED pack, replay-gated.
JOINED=$(IFS=+; echo "${ABS[*]}")
printf -v ARGS 'walk %q %q %q %q' "$JOINED" "$MAP" "$SCRIPT" "$TMP"
./gradlew :tools-wad:run --args="$ARGS" | tee "$TMP/walk.log"
grep -q "match=true" "$TMP/walk.log"
mkdir -p "$OUT"
# Clear any previous bake first: a stale PWAD from an older pack
# must never ride along unlisted in the APK.
rm -f "$OUT"/*.wad "$OUT"/*.sntc "$OUT/pack-manifest.json"
sha() { if command -v sha256sum >/dev/null; then sha256sum "$1" | cut -d' ' -f1; else shasum -a 256 "$1" | cut -d' ' -f1; fi; }
FILES_JSON=""
i=0
for w in "${ABS[@]}"; do
  if [ $i -eq 0 ]; then NAME="00-iwad.wad"; ROLE=iwad;
  else printf -v NAME '%02d-pwad.wad' "$i"; ROLE=pwad; fi
  cp "$w" "$OUT/$NAME"
  [ -n "$FILES_JSON" ] && FILES_JSON="$FILES_JSON,"$'\n'
  FILES_JSON="$FILES_JSON    {\"name\": \"$NAME\", \"role\": \"$ROLE\", \"sha256\": \"$(sha "$OUT/$NAME")\"}"
  i=$((i + 1))
done
cp "$TMP/walk.sntc" "$OUT/attract.sntc"
HASH=$(grep -o "replay stateSha256=[0-9a-f]*" "$TMP/walk.log" | cut -d= -f2)
SIZE=$(wc -c < "$OUT/attract.sntc" | tr -d ' ')
TICS=$(( (SIZE - 14) / 5 ))
cat > "$OUT/pack-manifest.json" <<EOF
{
  "pack": "$PACK",
  "map": "$MAP",
  "skill": $SKILL,
  "seed": $SEED,
  "attractTics": $TICS,
  "attractFinalHash": "$HASH",
  "files": [
$FILES_JSON,
    {"name": "attract.sntc", "role": "attract", "sha256": "$(sha "$OUT/attract.sntc")"}
  ]
}
EOF
echo "Baked $OUT pack=$PACK map=$MAP wads=${#ABS[@]} tics=$TICS hash=$HASH. Never commit these files."
