#!/bin/bash
# run.sh [desk|ours]: C++ in libraries, two of which need each other, built for this machine for desktop Java and by
# scripts/jni-lib.sh for ours (java-pic.wasm, beside JAVA_WASM or as it, and what tests/run.sh needs). Prints the program's output.
set -eu
here=$(cd "$(dirname "$0")" && pwd); J=$here/../..; mode=${1:-ours}; d=$(mktemp -d); trap 'rm -rf "$d"' EXIT
if [ "$mode" = ours ] && [ -f "$(dirname "$JAVA_WASM")/java-pic.wasm" ]; then export JAVA_WASM=$(dirname "$JAVA_WASM")/java-pic.wasm; fi
r=$d/root; mkdir -p "$r/app" "$r/work" "$r/tmp" "$r/home" "$d/cls"
"$DESKTOP_JAVA/bin/javac" -nowarn -d "$d/cls" "$here/Main.java"; "$DESKTOP_JAVA/bin/jar" --create --file "$r/app/m.jar" -C "$d/cls" .
if [ "$mode" = desk ]; then
  i="-I$DESKTOP_JAVA/include -I$DESKTOP_JAVA/include/linux"
  g++ -shared -fPIC -O2 -pthread $i "$here/two.cpp" -o "$r/app/libtwo.so"
  g++ -shared -fPIC -O2 -pthread $i "$here/one.cpp" -o "$r/app/libone.so" -L"$r/app" -ltwo -Wl,-rpath,'$ORIGIN'
  export LAUNCH_JAVA=$DESKTOP_JAVA/bin/java
else
  JNI_INCLUDE=$DESKTOP_JAVA/include bash "$J/scripts/jni-lib.sh" "$r/app/libtwo.so" "$here/two.cpp" >&2
  JNI_INCLUDE=$DESKTOP_JAVA/include bash "$J/scripts/jni-lib.sh" "$r/app/libone.so" "$here/one.cpp" -L"$r/app" -ltwo -Wl,--rpath='$ORIGIN' >&2
fi
LAUNCH_JAVA=${LAUNCH_JAVA:-} "$J/tests/launch.sh" "$r" "${T:-300}" -XX:-UsePerfData -Xlog:disable -Xlog:all=warning:stderr -Djava.library.path=@APP@ -Dapp=@APP@ --enable-native-access=ALL-UNNAMED -cp @APP@/m.jar Main && st=0 || st=$?
echo "[status $st]"
