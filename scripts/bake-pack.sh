#!/bin/bash
# UltraDooM multi-WAD pack bake (Op1): laptop/WSL only. Bakes
# IWAD + PWADs (load order, later lumps win) + recorded attract.sntc
# + pack-manifest.json (v2, explicit roles) into personal assets.
# Usage: scripts/bake-pack.sh <iwad> [pwad...] [--map E1M1]
#          [--script docs/phase01/scripts/e1m1-complete.txt]
#          [--pack ultradoom-op1] [--skill 2] [--seed 42]
#          [--music-dir <dir of D_PSX*.ogg>]  # Hodges Deck A, baked
#          [--out <dir>]  # bake target (default personal assets;
#          bake-megadoom.sh passes packs/<id> staging dirs)
#          [--pads <padId,padId...>]  # ArenaPad pads in this pack;
#          permission gate (tools-wad arenapad-gate) must pass or
#          the bake aborts before copying any pack bytes
#          as music-<lump>.ogg role=music; personal only, never git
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
MUSIC_DIR=
PADS=
OUT_DIR=
WADS=()
while [ $# -gt 0 ]; do
  case "$1" in
    --map) MAP=$2; shift 2;;
    --script) SCRIPT=$2; shift 2;;
    --pack) PACK=$2; shift 2;;
    --skill) SKILL=$2; shift 2;;
    --seed) SEED=$2; shift 2;;
    --music-dir) MUSIC_DIR=$2; shift 2;;
    --pads) PADS=$2; shift 2;;
    --out) OUT_DIR=$2; shift 2;;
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
case "$SKILL" in [1-5]) ;; *) echo "--skill must be 1-5: $SKILL" >&2; exit 1;; esac
case "$SEED" in ''|*[!0-9-]*) echo "--seed must be an integer: $SEED" >&2; exit 1;; esac
# --skill/--seed land in the manifest for NEW GAME only. The attract
# recording takes skill from the script file and seed is fixed 42 in
# tools-wad walk; do not read manifest skill as attract skill.
echo "note: manifest skill=$SKILL seed=$SEED = NEW GAME; attract skill from $SCRIPT, seed 42" >&2
ABS=()
for w in "${WADS[@]}"; do
  case "$w" in *+*) echo "WAD path must not contain '+': $w" >&2; exit 1;; esac
  [ -f "$w" ] || { echo "WAD not found: $w" >&2; exit 1; }
  case "$w" in /*) ABS+=("$w");; *) ABS+=("$ROOT/$w");; esac
done
command -v java >/dev/null || { echo "java not found: bake needs JDK 21 (tools-wad walk)" >&2; exit 1; }
# ArenaPad permission gate (Round3): declared pads must pass
# permissionGate for the personal build or the bake aborts here,
# before the attract walk and before any bytes reach assets/.
# No --pads = no pads in pack = gate is a no-op pass. A pad whose
# verbatim author txt is unhashed (e.g. dwango5-map01 today)
# denies even the personal bake: fail-closed by design.
if [ -n "$PADS" ]; then
  PAD_ARGS=$(printf '%s' "$PADS" | tr ',' ' ')
  case "$PAD_ARGS" in *[!a-z0-9\ -]*) echo "bad --pads list: $PADS" >&2; exit 1;; esac
  ./gradlew :tools-wad:run --args="arenapad-gate personal $PAD_ARGS" || {
    echo "ArenaPad gate denied pads=$PADS; bake aborted, nothing copied" >&2; exit 1; }
fi
# IWAD magic gate on the first file; PWAD magic mismatch is a
# runtime warning (old mods), not a bake failure.
MAGIC=$(head -c 4 "${ABS[0]}")
[ "$MAGIC" = "IWAD" ] || { echo "first file is not an IWAD (magic=$MAGIC): ${ABS[0]}" >&2; exit 1; }
OUT=${OUT_DIR:-app-android/src/personal/assets}
# The clear below deletes pack files in $OUT: refuse targets that
# could be anything but a bake directory.
case "$OUT" in
  ""|"."|"/"|"$ROOT"|"$HOME") echo "refusing --out target: $OUT" >&2; exit 1;;
esac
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
rm -f "$OUT"/*.wad "$OUT"/*.sntc "$OUT"/music-*.ogg "$OUT/pack-manifest.json"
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
# Hodges Deck A: copy OGG tracks as music-<lump>.ogg (lump =
# lowercase basename). Fail closed on bad names / empty dir.
MUSIC_COUNT=0
if [ -n "$MUSIC_DIR" ]; then
  [ -d "$MUSIC_DIR" ] || { echo "music dir not found: $MUSIC_DIR" >&2; exit 1; }
  for f in "$MUSIC_DIR"/*.ogg "$MUSIC_DIR"/*.OGG; do
    [ -f "$f" ] || continue
    BASE=$(basename "$f")
    LUMP=$(printf '%s' "${BASE%.*}" | tr '[:upper:]' '[:lower:]')
    case "$LUMP" in
      *[!a-z0-9_]*|'') echo "bad music lump name: $BASE" >&2; exit 1;;
    esac
    NAME="music-$LUMP.ogg"
    [ ! -f "$OUT/$NAME" ] || { echo "duplicate music lump: $LUMP" >&2; exit 1; }
    cp "$f" "$OUT/$NAME"
    FILES_JSON="$FILES_JSON,"$'\n'"    {\"name\": \"$NAME\", \"role\": \"music\", \"sha256\": \"$(sha "$OUT/$NAME")\"}"
    MUSIC_COUNT=$((MUSIC_COUNT + 1))
  done
  [ "$MUSIC_COUNT" -ge 1 ] || { echo "no .ogg tracks in $MUSIC_DIR" >&2; exit 1; }
fi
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
echo "Baked $OUT pack=$PACK map=$MAP wads=${#ABS[@]} music=$MUSIC_COUNT tics=$TICS hash=$HASH. Never commit these files."
