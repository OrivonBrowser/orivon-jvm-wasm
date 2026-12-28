#!/bin/bash
# SPDX-License-Identifier: MIT
# build.sh <out folder>: fake_java.c with the real wasm_display.c, for Linux (fake_java) and, where the kit is, for Orivon's
# host (fake_java.wasm). DESKTOP_JAVA names a JDK of the release the sources are of.
set -e
: "${DESKTOP_JAVA:?}"; OUT=$1; mkdir -p "$OUT/h" "$OUT/classes"
HERE=$(cd "$(dirname "$0")" && pwd); PORT=$HERE/../../../../port/awt/java.desktop
_JAVA_OPTIONS= JAVA_TOOL_OPTIONS= "$DESKTOP_JAVA/bin/javac" -d "$OUT/classes" -h "$OUT/h" "$PORT/orivon/classes/sun/awt/wasm/WasmDisplay.java"
INC="-I$DESKTOP_JAVA/include -I$DESKTOP_JAVA/include/linux -I$OUT/h"
cc -O2 -Wall -Wno-unused-parameter $INC -o "$OUT/fake_java" "$HERE/fake_java.c" "$PORT/orivon/native/libawt_wasm/wasm_display.c" -lpthread
if command -v orivon-cc > /dev/null; then
  orivon-cc -O2 -Wall -Wno-unused-parameter $INC -o "$OUT/fake_java.wasm" "$HERE/fake_java.c" "$PORT/orivon/native/libawt_wasm/wasm_display.c" -lpthread
fi
