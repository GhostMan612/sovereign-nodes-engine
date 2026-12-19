#!/bin/bash
# Headless tools-wad runner (lane09): runs the tools-wad CLI
# (walk / arenapad-gate / inspect / ...) with NO Gradle and NO
# network -- for bake machines/VMs where the Gradle wrapper
# download or Android toolchain is unavailable. Compiles
# engine-core + engine-vanilla + engine-ext + tools-wad main
# sources in one kotlinc unit (same recipe as the swarm suite
# runner) into a git-ignored cache, rebuilds only when a .kt
# source is newer than the cache stamp, then execs the CLI with
# argv passed through untouched (no shell re-parsing).
#
# Usage: scripts/tools-wad-headless.sh <tools-wad args...>
#        SNE_TOOLS_WAD_RUNNER=headless scripts/bake-pack.sh ...
# Toolchain discovery (first hit wins, nothing is downloaded):
#   java:     $SNE_JAVA, $JAVA_HOME/bin/java,
#             ~/workspace/toolchains/jdk-*/bin/java, PATH java
#   kotlinc:  $SNE_KOTLINC_JAR, else the kotlin-compiler-
#             embeddable jar under ~/workspace/toolchains/m2
#   stdlib:   $SNE_KOTLIN_STDLIB, else kotlin-stdlib jar beside it
# Cache: $SNE_TOOLS_WAD_CACHE or <repo>/.tools-wad-headless/
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
CACHE=${SNE_TOOLS_WAD_CACHE:-$ROOT/.tools-wad-headless}
CLASSES=$CACHE/classes
STAMP=$CLASSES/.stamp

pick() { # first existing file among args, else empty
  local f; for f in "$@"; do [ -n "$f" ] && [ -f "$f" ] && { echo "$f"; return; }; done
}
JAVA=$(pick "${SNE_JAVA:-}" "${JAVA_HOME:-/nonexistent}/bin/java" \
  "$HOME"/workspace/toolchains/jdk-*/bin/java "$(command -v java || true)")
KOTLINC_JAR=$(pick "${SNE_KOTLINC_JAR:-}" \
  "$HOME"/workspace/toolchains/m2/org/jetbrains/kotlin/kotlin-compiler-embeddable/*/kotlin-compiler-embeddable-*.jar)
# stdlib must match the compiler version (an older stdlib on the
# compiler classpath dies with NoClassDefFoundError); derive the
# version from the embeddable jar path .../<ver>/...-<ver>.jar.
KOTLIN_VER=$(basename "$KOTLINC_JAR" .jar); KOTLIN_VER=${KOTLIN_VER##*-}
STDLIB=$(pick "${SNE_KOTLIN_STDLIB:-}" \
  "$HOME/workspace/toolchains/m2/org/jetbrains/kotlin/kotlin-stdlib/$KOTLIN_VER/kotlin-stdlib-$KOTLIN_VER.jar")
ANN=$(pick "$HOME"/workspace/toolchains/m2/org/jetbrains/annotations/*/annotations-*.jar)
COR=$(pick "$HOME"/workspace/toolchains/m2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/*/kotlinx-coroutines-core-jvm-*.jar)
[ -n "$JAVA" ] || { echo "tools-wad-headless: no java found (set SNE_JAVA or JAVA_HOME)" >&2; exit 1; }
[ -n "$KOTLINC_JAR" ] || { echo "tools-wad-headless: no kotlin-compiler-embeddable jar (set SNE_KOTLINC_JAR); not downloading" >&2; exit 1; }
[ -n "$STDLIB" ] || { echo "tools-wad-headless: no kotlin-stdlib jar (set SNE_KOTLIN_STDLIB)" >&2; exit 1; }

SRC_DIRS=("$ROOT/engine-core/src/main" "$ROOT/engine-vanilla/src/main"
          "$ROOT/engine-ext/src/main" "$ROOT/tools-wad/src/main")
needs_build=0
[ -f "$STAMP" ] || needs_build=1
if [ $needs_build -eq 0 ]; then
  newer=$(find "${SRC_DIRS[@]}" -name '*.kt' -newer "$STAMP" -print -quit)
  [ -n "$newer" ] && needs_build=1
  [ "$0" -nt "$STAMP" ] && needs_build=1
fi

if [ $needs_build -eq 1 ]; then
  mkdir -p "$CACHE"
  # Serialize concurrent first builds; a stale lock (killed
  # compile) is reported, not silently broken.
  if ! mkdir "$CACHE/.build-lock" 2>/dev/null; then
    echo "tools-wad-headless: build lock held: $CACHE/.build-lock (remove if stale)" >&2
    exit 1
  fi
  trap 'rmdir "$CACHE/.build-lock" 2>/dev/null || true' EXIT
  TMP_CLASSES=$CACHE/classes.new.$$
  rm -rf "$CACHE"/classes.new.*; mkdir -p "$TMP_CLASSES"
  find "${SRC_DIRS[@]}" -name '*.kt' > "$CACHE/sources.txt"
  echo "tools-wad-headless: compiling $(wc -l < "$CACHE/sources.txt" | tr -d ' ') sources -> $CLASSES" >&2
  COMPILER_CP="$KOTLINC_JAR:$STDLIB"
  [ -n "$ANN" ] && COMPILER_CP="$COMPILER_CP:$ANN"
  [ -n "$COR" ] && COMPILER_CP="$COMPILER_CP:$COR"
  "$JAVA" -Xmx1536m -XX:+UseSerialGC -cp "$COMPILER_CP" \
    org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
    -no-stdlib -no-reflect -cp "$STDLIB" -d "$TMP_CLASSES" @"$CACHE/sources.txt"
  touch "$TMP_CLASSES/.stamp"
  rm -rf "$CLASSES.old"; [ -d "$CLASSES" ] && mv "$CLASSES" "$CLASSES.old"
  mv "$TMP_CLASSES" "$CLASSES"; rm -rf "$CLASSES.old"
  trap - EXIT; rmdir "$CACHE/.build-lock"
fi

exec "$JAVA" -cp "$CLASSES:$STDLIB" \
  dev.sovereign.nodesengine.tools.WadInspectorKt "$@"
