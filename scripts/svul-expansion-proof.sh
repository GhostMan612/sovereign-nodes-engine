#!/bin/bash
# Original SVUL expansion surfaces: generate both sets -> render
# IN-ENGINE (door/sky/HUD/flats/frames C-D/rotations 1-8).
# Generators live in-repo; .wad/PNG output is git-ignored and must
# never be committed. Hash-gated to the known original sets;
# merges through PackLoader (no BYO/import/SAF).
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT"
LANE05=docs/phase01/swarm-2026-12-18/lane05-assets
EXP=docs/phase01/swarm-b-2026-12-19/lane02-assets-music
python3 "$LANE05/generate_assets.py" >/dev/null
python3 "$EXP/generate_svul_expansion.py" >/dev/null
scripts/tools-wad-headless.sh svul-expansion-proof \
  "$LANE05/out/svul-sample.wad" "$EXP/out/svul-expansion.wad" \
  "$EXP/out/expansion-proof.png"
