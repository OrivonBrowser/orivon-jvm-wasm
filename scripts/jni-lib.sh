#!/bin/bash
# jni-lib.sh <out.so> <sources and compiler options>...: a library for System.loadLibrary of this Java, from C and C++ sources
# written for Linux, with the orivon-wasix kit (KIT, or orivon-cc on PATH). The site ships the file in java.library.path.
#
#   scripts/jni-lib.sh libfoo.so foo.c bar.cpp -Iinclude -DNAME=1 -L<folder> -lz
#
# jni.h is that of a desktop JDK: JNI_INCLUDE=<jdk>/include, else JAVA_HOME's, else DESKTOP_JAVA's. A .c file is C, any other
# source C++. A C++ library carries its own C++ runtime, as one built with -static-libstdc++ does on Linux. What a library
# takes from the C library it takes from Java's program; a library it needs itself is named after the sources (-L -l).
set -euo pipefail
[ $# -ge 2 ] || { echo "usage: jni-lib.sh <out.so> <sources and options>..." >&2; exit 2; }
out=$1; shift
[ -z "${KIT:-}" ] || export PATH="$KIT/bin:$PATH"
export ORIVON_BUILD=pic
include=${JNI_INCLUDE:-${JAVA_HOME:-${DESKTOP_JAVA:?set JNI_INCLUDE to the include folder of a JDK}}/include}
[ -f "$include/jni.h" ] || { echo "jni-lib.sh: no jni.h in $include (JNI_INCLUDE)" >&2; exit 1; }
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
flags=() sources=() link=()
while [ $# -gt 0 ]; do
  case $1 in
    -I|-D|-U|-include|-isystem) flags+=("$1" "$2"); shift ;;
    -L|-l) link+=("$1$2"); shift ;;
    -L*|-l*|-Wl,*|*.a|*.o) link+=("$1") ;;
    -*) flags+=("$1") ;;
    *) sources+=("$1") ;;
  esac
  shift
done
[ ${#sources[@]} -gt 0 ] || { echo "jni-lib.sh: no source" >&2; exit 2; }
cxx=no objects=() n=0
for s in "${sources[@]}"; do
  n=$((n + 1)); o=$tmp/$n.o
  case $s in
    *.c) orivon-cc -O2 -c "$s" -o "$o" -I"$include" -I"$include/linux" ${flags[@]+"${flags[@]}"} ;;
    *) cxx=yes; orivon-c++ -O2 -c "$s" -o "$o" -I"$include" -I"$include/linux" ${flags[@]+"${flags[@]}"} ;;
  esac
  objects+=("$o")
done
if [ $cxx = yes ]; then orivon-c++ -shared "${objects[@]}" ${link[@]+"${link[@]}"} -lc++ -lc++abi -lunwind -o "$out"
else orivon-cc -shared "${objects[@]}" ${link[@]+"${link[@]}"} -o "$out"; fi
echo "jni-lib.sh: $out"
