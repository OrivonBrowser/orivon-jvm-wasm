#!/bin/bash
# run.sh [desk|ours] [--sun]: every method of Unsafe, compiled by the desktop javac, run on desktop Java or ours (JAVA_WASM and
# what tests/run.sh needs). LAUNCH_OPTIONS as there.
set -eu
here=$(cd "$(dirname "$0")" && pwd); mode=${1:-ours}; d=$(mktemp -d); trap 'rm -rf "$d"' EXIT
r=$d/root; mkdir -p "$r/app" "$r/work" "$r/tmp" "$r/home" "$d/cls"
python3 -I "$here/gen.py" "$d" ${2:-}
exports="--add-exports=java.base/jdk.internal.misc=ALL-UNNAMED"
"$DESKTOP_JAVA/bin/javac" -nowarn -XDsuppressNotes $exports -d "$d/cls" "$d/Main.java" 2> "$d/javac.log" || { cat "$d/javac.log"; exit 1; }
"$DESKTOP_JAVA/bin/jar" --create --file "$r/app/m.jar" -C "$d/cls" .
[ "$mode" != desk ] || export LAUNCH_JAVA=$DESKTOP_JAVA/bin/java
"$here/../launch.sh" "$r" "${T:-600}" -XX:-UsePerfData -Xlog:disable -Xlog:all=warning:stderr $exports -cp @APP@/m.jar Main && st=0 || st=$?
echo "[status $st]"
