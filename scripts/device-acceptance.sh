#!/bin/bash
# Device acceptance recorder (Round 11, fe1ee2c package):
# docs/phase01/DEVICE-ACCEPTANCE-FE1EE2C.md
# Usage: scripts/device-acceptance.sh <adb-serial> <out-dir>
#        scripts/device-acceptance.sh --help
# Collects read-only evidence for one cold start: device props,
# package version, am start -W timing, meminfo, ANR/fatal logcat
# grep. It does NOT install, clear data, or judge pass/fail; the
# human checklist in the package doc does that. Run it once per
# phase/device; keep the out-dir with the QA D15 record.
set -euo pipefail

if [ "${1:-}" = "--help" ] || [ $# -ne 2 ]; then
  echo "usage: $0 <adb-serial> <out-dir>" >&2
  echo "example: $0 <blu-serial> ~/device-records/blu-freedoom-release" >&2
  [ "${1:-}" = "--help" ] && exit 0 || exit 2
fi
SERIAL=$1
OUT=$2
PKG=dev.sovereign.ultradoom
ACT=$PKG/dev.sovereign.nodesengine.app.MainActivity

command -v adb >/dev/null || { echo "adb not on PATH (set ANDROID_HOME/platform-tools)" >&2; exit 1; }
mkdir -p "$OUT"
REC="$OUT/record.txt"

{
  echo "== device-acceptance record =="
  echo "date: $(date -Is 2>/dev/null || date)"
  echo "serial: $SERIAL"
  echo "repo head: $(git rev-parse --short HEAD 2>/dev/null || echo unknown)"
  echo
  echo "-- props --"
  for p in ro.product.model ro.product.device ro.build.version.release \
           ro.build.version.sdk ro.product.cpu.abi; do
    echo "$p=$(adb -s "$SERIAL" shell getprop "$p" | tr -d '\r')"
  done
  echo
  echo "-- package --"
  adb -s "$SERIAL" shell dumpsys package "$PKG" \
    | grep -E 'versionName|versionCode|firstInstallTime|lastUpdateTime' || true
  echo
  echo "-- cold start (force-stop, then am start -W) --"
  adb -s "$SERIAL" shell am force-stop "$PKG"
  adb -s "$SERIAL" logcat -c
  adb -s "$SERIAL" shell am start -W -n "$ACT"
  echo "(TotalTime = process start, NOT title; time loading->title by eye)"
  sleep 5
  echo
  echo "-- meminfo (head) --"
  adb -s "$SERIAL" shell dumpsys meminfo "$PKG" | head -n 30 || true
  echo
  echo "-- ANR / fatal grep (empty is good) --"
  adb -s "$SERIAL" logcat -d \
    | grep -iE 'ANR in|Input dispatching timed out|FATAL EXCEPTION|AndroidRuntime.*ultradoom' \
    || echo "none found"
  echo
  echo "-- errors tail --"
  adb -s "$SERIAL" logcat -d -v time '*:E' | tail -n 50 || true
} | tee "$REC"

echo "Record written: $REC"
echo "Now fill the human checklist in docs/phase01/DEVICE-ACCEPTANCE-FE1EE2C.md"
