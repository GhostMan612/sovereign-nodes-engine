#!/usr/bin/env bash
# Plays UltraDooM maps by itself and checks joined maps. See README.md beside this file.
#
#   test-player.sh build
#   test-player.sh walk     MAP [WAD ...] [monsters] [classic] [keepkeys] [verbose] [maxtics=N]
#   test-player.sh play     MAP [WAD ...] [maxtics=N]   (monsters in, real FIRE, frames; eyes proof)
#   test-player.sh back     MAP WAD [WAD ...] [classic] [keepkeys] [verbose] [maxtics=N]
#   test-player.sh switches MAP WAD [WAD ...] [classic]
#   test-player.sh saves    MAP [WAD ...] [every=N]
#   test-player.sh shots    MAP [WAD ...] [TIC=NAME] [TIC:X,Y,ANGLE=NAME]
#   test-player.sh view     PLAN [WAD ...] "command" ["command" ...]
#
# Settings, all of them environment variables:
#   SNE_ROOT          your checkout of sovereign-nodes-engine
#   DOOM_WAD          your own DOOM.WAD. It is always loaded first; WADs named after MAP are loaded on top
#   TEST_PLAYER_OUT   folder for everything these tools write. Keep it outside every git repository
#   SNE_JAVA          optional: the java to use (21 or newer). Otherwise JAVA_HOME, then java on the PATH
#   SNE_KOTLIN_LIB    optional: folder with the Kotlin compiler jars. Otherwise Gradle's own are looked up
#
# Ends with 0 when the check passed, 1 when it did not, 2 when something is missing.
set -u
HERE=$(cd "$(dirname "$0")" && pwd -P)
stop() { echo "test-player: $*" >&2; exit 2; }

need_root() {
  [ -n "${SNE_ROOT:-}" ] || stop "SNE_ROOT is not set. Point it at your checkout of sovereign-nodes-engine"
  [ -d "$SNE_ROOT/engine-core/src/main" ] || stop "SNE_ROOT=$SNE_ROOT has no engine-core/src/main in it, so it is not the engine's checkout"
  ROOT=$(cd "$SNE_ROOT" && pwd -P)
}
need_wad() {
  [ -n "${DOOM_WAD:-}" ] || stop "DOOM_WAD is not set. Point it at your own DOOM.WAD"
  [ -f "$DOOM_WAD" ] || stop "DOOM_WAD=$DOOM_WAD is not a file"
}
# Fails closed: any doubt about a git repository refuses. Inherited GIT_* must not steer the probe.
in_git() {  # $1 = existing folder
  local up=$1
  if command -v git >/dev/null; then
    local probe; probe=$(env -u GIT_DIR -u GIT_WORK_TREE -u GIT_CEILING_DIRECTORIES -u GIT_DISCOVERY_ACROSS_FILESYSTEM \
      git -C "$up" rev-parse --is-inside-work-tree --is-inside-git-dir --is-bare-repository 2>/dev/null) || probe=""
    case "$probe" in *true*) return 0;; esac
    [ -n "$probe" ] && return 1
  fi
  while :; do  # no git, or git could not answer: scan ancestors by hand
    [ -e "$up/.git" ] && return 0
    [ -f "$up/HEAD" ] && [ -d "$up/objects" ] && [ -d "$up/refs" ] && return 0
    [ "$up" = / ] && return 1
    up=$(dirname "$up")
  done
}
need_out() {
  [ -n "${TEST_PLAYER_OUT:-}" ] || stop "TEST_PLAYER_OUT is not set. Name a folder for the results, outside every git repository"
  local up=$TEST_PLAYER_OUT; while [ ! -d "$up" ]; do up=$(dirname "$up"); done
  up=$(cd "$up" && pwd -P)
  if in_git "$up"; then
    stop "TEST_PLAYER_OUT=$TEST_PLAYER_OUT lies inside a git repository. Pictures and walks come from your own WAD and must not end up in one"
  fi
  mkdir -p "$TEST_PLAYER_OUT" || stop "TEST_PLAYER_OUT=$TEST_PLAYER_OUT can't be made"
  OUT=$(cd "$TEST_PLAYER_OUT" && pwd -P)
  if in_git "$OUT"; then stop "TEST_PLAYER_OUT=$TEST_PLAYER_OUT lies inside a git repository"; fi
}
# A pre-planted symlink under OUT must not smuggle writes into a repo.
guard_child() {  # $1 = path under OUT that is about to be written through
  [ -e "$1" ] || [ -L "$1" ] || return 0
  local real; real=$(cd "$(dirname "$1")" 2>/dev/null && pwd -P) || stop "$1 can't be resolved"
  case "$real/" in "$OUT/"*) ;; *) stop "$1 points outside TEST_PLAYER_OUT; refusing to write through it";; esac
  if [ -d "$1" ]; then real=$(cd "$1" && pwd -P); case "$real/" in "$OUT/"*) ;; *) stop "$1 points outside TEST_PLAYER_OUT; refusing";; esac
  elif [ -L "$1" ]; then real=$(readlink -f "$1") || stop "$1 can't be resolved"; case "$real" in "$OUT/"*) ;; *) stop "$1 points outside TEST_PLAYER_OUT; refusing";; esac; fi
}
need_java() {
  JAVA=${SNE_JAVA:-}
  [ -n "$JAVA" ] || { [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ] && JAVA=$JAVA_HOME/bin/java; }
  [ -n "$JAVA" ] || JAVA=$(command -v java) || stop "no java found. Install JDK 21, or set SNE_JAVA"
  local v; v=$("$JAVA" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -1)
  [ -n "$v" ] || stop "$JAVA does not run"
  [ "$v" -ge 21 ] || stop "$JAVA is version $v, and the engine needs 21 or newer"
}

# The compiler's jars lie side by side in Gradle's lib folder, or spread over a Maven folder tree. Both work.
need_kotlin() {
  local dir found="" gradle; KLIB=""
  if [ -n "${SNE_KOTLIN_LIB:-}" ]; then
    [ -d "$SNE_KOTLIN_LIB" ] || stop "SNE_KOTLIN_LIB=$SNE_KOTLIN_LIB is not a folder"
    KLIB=$SNE_KOTLIN_LIB
  else
    gradle=$(command -v gradle || true); [ -n "$gradle" ] && gradle=$(readlink -f "$gradle" 2>/dev/null || echo "$gradle")
    for dir in "${GRADLE_HOME:-/nonexistent}/lib" "${GRADLE_USER_HOME:-$HOME/.gradle}/wrapper/dists" \
               "${gradle:+$(dirname "$(dirname "$gradle")")/lib}" ; do
      [ -n "$dir" ] && [ -d "$dir" ] || continue
      found=$(find "$dir" -name 'kotlin-compiler-embeddable-[0-9]*.jar' 2>/dev/null | head -1)
      [ -n "$found" ] && { KLIB=$dir; break; }
    done
    [ -n "$KLIB" ] || stop "no Kotlin compiler found. Run ./gradlew once in SNE_ROOT (it brings one), or set SNE_KOTLIN_LIB to a folder that holds kotlin-compiler-embeddable-*.jar and the jars it needs"
  fi
  COMPILER=$(find "$KLIB" -name 'kotlin-compiler-embeddable-[0-9]*.jar' | LC_ALL=C sort | tail -1)
  [ -n "$COMPILER" ] || stop "no kotlin-compiler-embeddable-*.jar in $KLIB"
  KVER=$(basename "$COMPILER" .jar); KVER=${KVER#kotlin-compiler-embeddable-}
  # jars of the same Gradle, when several lie next to each other in wrapper/dists
  local near; near=$(dirname "$COMPILER"); [ -f "$near/kotlin-stdlib-$KVER.jar" ] && KLIB=$near
  STDLIB=$(find "$KLIB" -name "kotlin-stdlib-$KVER.jar" | head -1)
  [ -n "$STDLIB" ] || stop "no kotlin-stdlib-$KVER.jar in $KLIB, and it has to match the compiler"
  KCP=$COMPILER:$STDLIB
  for dir in "kotlin-script-runtime-$KVER" "kotlin-reflect-*" "kotlin-daemon-embeddable-$KVER" "kotlinx-coroutines-core-jvm-*" "annotations-[0-9]*" "trove4j-*"; do
    found=$(find "$KLIB" -name "$dir.jar" | LC_ALL=C sort | tail -1); [ -n "$found" ] && KCP=$KCP:$found
  done
  # the engine leaves loops from inside inline lambdas, which compilers before 2.2 only allow when asked
  KFLAGS=""; case "$KVER" in 1.*|2.0.*|2.1.*) KFLAGS="-XXLanguage:+BreakContinueInInlineLambdas";; esac
}

# Compiles the engine and these tools together. Done again only when a source file changed.
build() {
  need_root; need_out; need_java; need_kotlin
  local mods="engine-core/src/main engine-vanilla/src/main engine-ext/src/main tools-wad/src/main" key list work
  for key in $mods; do [ -d "$ROOT/$key" ] || stop "SNE_ROOT has no $key"; done
  guard_child "$OUT/classes"; mkdir -p "$OUT/classes"
  key=$( (cd "$ROOT" && find $mods -name '*.kt' | LC_ALL=C sort | xargs cksum; cd "$HERE" && cksum src/*.kt; echo "$KVER") | cksum | tr ' ' '-')
  CLASSES=$OUT/classes/$key
  [ -d "$CLASSES" ] && return 0
  work=$CLASSES.building
  mkdir "$work" 2>/dev/null || stop "another build is at work in $work. If none is, delete that folder"
  list=$work/sources.txt
  (cd "$ROOT" && find $mods -name '*.kt' | LC_ALL=C sort) > "$list"
  for key in "$HERE"/src/*.kt; do printf '"%s"\n' "$key"; done >> "$list"
  echo "test-player: compiling $(wc -l < "$list" | tr -d ' ') files with Kotlin $KVER, about a minute" >&2
  if ! (cd "$ROOT" && "$JAVA" -Xmx3g -cp "$KCP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn $KFLAGS \
        -jvm-target 21 -cp "$STDLIB" -d "$work" "@$list") > "$work.log" 2>&1; then
    mv "$work" "$work.failed.$$"; grep "error:" "$work.log" | head -20 >&2; stop "the engine and the tools do not compile together. Everything the compiler said: $work.log"
  fi
  mv "$work" "$CLASSES"
}

check() {     # walk, back, switches, saves and shots: MAP, then WADs and options in any order
  local command=$1 map=${2:-}; shift; [ $# -gt 0 ] && shift
  [ -n "$map" ] || stop "name a map, for example: test-player.sh $command E1M1"
  need_wad; local args=(--wad "$DOOM_WAD") a
  for a in "$@"; do case "$a" in
    *.wad|*.WAD) [ -f "$a" ] || stop "no such WAD: $a"; args+=(--wad "$a");;
    *) args+=("$a");;
  esac; done
  map=$(printf %s "$map" | tr '[:lower:]' '[:upper:]')  # Main.kt uppercases; guard the path Java will write
  build; guard_child "$OUT/$map"; guard_child "$OUT/$map/shots"; guard_child "$OUT/$map/frames"; guard_child "$OUT/$map/play.txt"
  for a in "$OUT/$map"/* "$OUT/$map"/.[!.]* "$OUT/$map"/frames/* "$OUT/$map"/frames/.[!.]* \
           "$OUT/$map"/frames/*/* "$OUT/$map"/shots/* "$OUT/$map"/shots/.[!.]* "$OUT/$map"/shots/*/*; do
    guard_child "$a"; done  # hidden and nested children too (R86 review L-2)  # planted child symlinks (start.png etc.)
  "$JAVA" -Xmx3g -cp "$CLASSES:$STDLIB" testplayer.MainKt "$command" "$map" --out "$OUT" "${args[@]}" 2> >(grep -v '^Picked up ' >&2)
}

view() {
  local plan=${1:-}; [ $# -ge 2 ] || stop 'usage: test-player.sh view PLAN [WAD ...] "at X Y ANGLE" "shot view.png"'
  shift; need_root; need_wad; need_out
  [ -f "$ROOT/scripts/build_operation.py" ] || stop "SNE_ROOT has no scripts/build_operation.py, which the viewer builds the map with"
  if [ -f "$plan" ]; then plan=$(cd "$(dirname "$plan")" && pwd -P)/$(basename "$plan")
  elif [ -f "$ROOT/scripts/plans/$plan" ]; then plan=$ROOT/scripts/plans/$plan
  else stop "no plan $plan here or in SNE_ROOT/scripts/plans"; fi
  command -v python3 >/dev/null || stop "the viewer needs python3"
  python3 -c 'import numpy, PIL' 2>/dev/null || stop "the viewer needs the Python packages numpy and Pillow"
  local wad over=(); wad=$(cd "$(dirname "$DOOM_WAD")" && pwd -P)/$(basename "$DOOM_WAD")
  while [ $# -gt 0 ] && [ -f "$1" ] && [[ ${1,,} == *.wad ]]; do over+=(--over "$(cd "$(dirname "$1")" && pwd -P)/$(basename "$1")"); shift; done
  [ $# -gt 0 ] || stop 'view needs at least one command, for example "check"'
  guard_child "$OUT/view"; mkdir -p "$OUT/view"; cd "$OUT/view" || stop "can't use $OUT/view"
  # it works on a copy, so "save" with no name never writes into the repository
  guard_child "$OUT/view/$(basename "$plan")"; cp "$plan" "$OUT/view/$(basename "$plan")" || stop "can't copy the plan"
  MAPCAM_BUILDER=$ROOT/scripts/build_operation.py python3 -I "$HERE/viewer/mapcam.py" "$OUT/view/$(basename "$plan")" "$wad" ${over[@]+"${over[@]}"} "$@"
}

case "${1:-}" in
  build) build; echo "test-player: ready ($CLASSES)";;
  walk|play|back|switches|saves|shots) check "$@";;
  view) shift; view "$@";;
  *) sed -n '2,21p' "$HERE/test-player.sh" | sed 's/^# \{0,1\}//'; exit 2;;
esac
