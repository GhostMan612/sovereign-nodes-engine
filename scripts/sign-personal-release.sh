#!/bin/bash
# Sign the personal release APK with the Android debug key so the
# R8 release build can be sideloaded for BLU/Moto perf proof.
# Personal sideload ONLY: never distribute a debug-signed APK, and
# never use this for a public/Play build (real keystore = Glenn's
# vault-only call). Release as built is unsigned and will not install.
# Usage: scripts/sign-personal-release.sh <app-personal-release-unsigned.apk>
# Output: <same path with -unsigned replaced by -signed, else .signed.apk>
set -euo pipefail
APK=${1:?usage: sign-personal-release.sh <unsigned.apk>}
[ -f "$APK" ] || { echo "APK not found: $APK" >&2; exit 1; }
: "${ANDROID_HOME:?set ANDROID_HOME to the WSL Android SDK}"
BT=$(ls -d "$ANDROID_HOME"/build-tools/*/ 2>/dev/null | sort -V | tail -n 1)
[ -n "$BT" ] || { echo "no build-tools under $ANDROID_HOME" >&2; exit 1; }
KS=${ANDROID_DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}
[ -f "$KS" ] || {
  echo "debug keystore not found: $KS" >&2
  echo "build/install a debug APK once, or set ANDROID_DEBUG_KEYSTORE" >&2
  exit 1
}
case "$APK" in
  *-unsigned.apk) OUT=${APK%-unsigned.apk}-signed.apk ;;
  *) OUT=${APK%.apk}.signed.apk ;;
esac
ALIGNED=$(mktemp "${TMPDIR:-/tmp}/ultradoom-aligned.XXXXXX.apk")
trap 'rm -f "$ALIGNED"' EXIT
# zipalign before signing; -P 16 = 16 KB page alignment check/build.
"$BT/zipalign" -f -P 16 -v 4 "$APK" "$ALIGNED" >/dev/null
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android \
  --key-pass pass:android --out "$OUT" "$ALIGNED"
"$BT/apksigner" verify --verbose "$OUT" | head -n 5
"$BT/zipalign" -c -P 16 -v 4 "$OUT" >/dev/null && echo "zipalign -P 16: OK"
sha256sum "$OUT" 2>/dev/null || shasum -a 256 "$OUT"
echo "Signed (debug key, sideload only): $OUT"
