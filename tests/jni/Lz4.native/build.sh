#!/usr/bin/env bash
# build.sh <out.so>: lz4-java's native library (its two .c files over LZ4 and xxHash) for this Java.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); . "$here/../fetch-source.sh"
out=$(realpath -m "$1")
get lz4-java https://github.com/lz4/lz4-java/archive/refs/tags/1.8.0.tar.gz c4a49548ce66e4db1c208a92e5320ac61ce26e7490b79cfb813c06269676705c
get lz4 https://github.com/lz4/lz4/archive/refs/tags/v1.9.3.tar.gz 030644df4611007ff7dc962d981f390361e6c97a34e5cbc393ddfbe019ffe2c1
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT; cd "$work"
# The headers its build makes with javah.
"$DESKTOP_JAVA/bin/javac" -proc:none -nowarn -h . -d classes -cp "$here/../../jars/lib/lz4-java-1.8.0.jar" "$src/lz4-java/src/java/net/jpountz/lz4/LZ4JNI.java" "$src/lz4-java/src/java/net/jpountz/xxhash/XXHashJNI.java"
"$here/../../../scripts/jni-lib.sh" "$out" "$src"/lz4/lib/lz4.c "$src"/lz4/lib/lz4hc.c "$src"/lz4/lib/xxhash.c "$src"/lz4-java/src/jni/*.c -I. -I"$src/lz4/lib"
