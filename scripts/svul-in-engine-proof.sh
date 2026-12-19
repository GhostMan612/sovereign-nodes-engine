#!/bin/bash
# Original SVUL assets: generate -> validate -> render IN-ENGINE.
# Generator + validator live in-repo (lane05); the .wad/PNG output
# lands in that lane's out/ which is git-ignored (`*.wad`, `out/`)
# and must never be committed. The JDK leg merges the generated
# PWAD over a synthetic stub IWAD through PackLoader and renders
# the proof room with the real Renderer (SvulProof), fail-closed
# on the known original-set sha256. No BYO/import: the only input
# is the in-repo generator's own output.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT"
LANE=docs/phase01/swarm-2026-12-18/lane05-assets
python3 "$LANE/generate_assets.py" >/dev/null
python3 "$LANE/validate_assets.py" | tail -n 1
./gradlew :tools-wad:run --args="svul-proof $LANE/out/svul-sample.wad $LANE/out/in-engine-proof.png"
