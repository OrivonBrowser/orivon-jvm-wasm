#!/bin/bash
# run.sh <folder> <name> <desktop|ours|full>: one program of gen.py's folder on desktop Java, on ours with the modules the plugin chose for it (slim.mjs
# made them), or on ours with all; writes <mode>.out, .err and .rc beside its Main.java, for one to compare. DIST: a built dist/; SHIM and DESKTOP_JAVA as for tests/run.sh.
set -u
here=$(cd "$(dirname "$0")" && pwd); M=$1/j/$2 n=$2 mode=$3; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS; : "${DESKTOP_JAVA:?}"
extra=(); [ "$n" = vector ] && extra=(--add-modules jdk.incubator.vector)
[ -f "$M/app.jar" ] || { mkdir -p "$M/classes"; "$DESKTOP_JAVA/bin/javac" "${extra[@]}" -nowarn -d "$M/classes" "$M/Main.java" && "$DESKTOP_JAVA/bin/jar" --create --file "$M/app.jar" -C "$M/classes" .; } > "$M/javac.log" 2>&1 || { cat "$M/javac.log"; exit 1; }
[ "$mode" != ours ] || [ -d "$M/home-image" ] || node "$here/slim.mjs" "$1" "$n" || exit 1
r=$M/root-$mode; rm -rf "$r"; mkdir -p "$r/app" "$r/work" "$r/tmp" "$r/home"; cp "$M/app.jar" "$r/app/"
if [ "$mode" = desktop ]; then export LAUNCH_JAVA=$DESKTOP_JAVA/bin/java
else export JAVA_WASM=$DIST/java.wasm JAVA_HOME_IMAGE=$DIST/jdk JSPAWNHELPER=$DIST/jspawnhelper.wasm; [ "$mode" != ours ] || export JAVA_HOME_IMAGE=$M/home-image; fi
timeout 120 "$here/../../launch.sh" "$r" 90 "${extra[@]}" -cp @APP@/app.jar Main > "$M/$mode.out" 2> "$M/$mode.err"; echo $? > "$M/$mode.rc"
