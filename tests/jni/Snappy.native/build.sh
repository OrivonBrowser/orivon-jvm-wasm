#!/usr/bin/env bash
# build.sh <out.so>: snappy-java's native library (its two .cpp files over Snappy and bitshuffle) for this Java.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); . "$here/../fetch-source.sh"
out=$(realpath -m "$1")
get snappy https://github.com/google/snappy/archive/refs/tags/1.1.10.tar.gz 49d831bffcc5f3d01482340fe5af59852ca2fe76c3e05df0e67203ebbe0f1d90
get bitshuffle https://github.com/kiyo-masui/bitshuffle/archive/0.3.4.tar.gz 275a5f329b9eba2e4e7a540e8a4211f01a919a59f2b428299da680c7f0a15c3e
get snappy-java https://github.com/xerial/snappy-java/archive/refs/tags/v1.1.10.8.tar.gz 8bd5072fd984983a5709a8ea4b2e8a4457c4f16a134d3d912789d3007f7f1649
S=$src/snappy B=$src/bitshuffle/src N=$src/snappy-java/src/main/java/org/xerial/snappy
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT; cd "$work"
# What Snappy's CMake would write.
sed -e 's/${PROJECT_VERSION_MAJOR}/1/' -e 's/${PROJECT_VERSION_MINOR}/1/' -e 's/${PROJECT_VERSION_PATCH}/10/' \
  -e 's/#cmakedefine01 \(.*\)/#define \1 0/' -e 's/${[A-Z0-9_]*}/0/g' "$S/snappy-stubs-public.h.in" > snappy-stubs-public.h
"$here/../../../scripts/jni-lib.sh" "$out" "$S"/snappy-sinksource.cc "$S"/snappy-stubs-internal.cc "$S"/snappy-c.cc "$S"/snappy.cc \
  "$B"/bitshuffle_core.c "$B"/iochain.c "$N"/SnappyNative.cpp "$N"/BitShuffleNative.cpp -I"$S" -I"$B" -I"$N" -I. -U__SSE2__
