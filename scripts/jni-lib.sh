#!/bin/bash
# jni-lib.sh <out.so> <sources and compiler options>...: a library for System.loadLibrary of this Java, from C and C++ sources
# written for Linux, with the orivon-wasix kit (KIT, or orivon-cc on PATH). The site ships the file in java.library.path.
#
#   scripts/jni-lib.sh libfoo.so foo.c bar.cpp -Iinclude -DNAME=1 -L<folder> -lz
#
# jni.h is that of a desktop JDK: JNI_INCLUDE=<jdk>/include, else JAVA_HOME's, else DESKTOP_JAVA's. A .c file is C, any other
# source C++. A C++ library carries its own C++ runtime, as one built with -static-libstdc++ does on Linux. What a library
# takes from the C library it takes from Java's program; a library it needs itself is named after the sources (-L -l). Its inline
# functions and templates are its own, whatever Java's program calls by the same names (own-functions.mjs, which needs node),
# and those with a C name are found at once by a thread that looks them up (looked-up.mjs).
set -euo pipefail
[ $# -ge 2 ] || { echo "usage: jni-lib.sh <out.so> <sources and options>..." >&2; exit 2; }
out=$1; shift
[ -z "${KIT:-}" ] || export PATH="$KIT/bin:$PATH"
here=$(cd "$(dirname "$0")" && pwd)
export ORIVON_BUILD=pic
include=${JNI_INCLUDE:-${JAVA_HOME:-${DESKTOP_JAVA:?set JNI_INCLUDE to the include folder of a JDK}}/include}
[ -f "$include/jni.h" ] || { echo "jni-lib.sh: no jni.h in $include (JNI_INCLUDE)" >&2; exit 1; }
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
# whole: what goes into the library itself. link: what only the last step is told.
flags=() sources=() whole=() link=() folders=()
while [ $# -gt 0 ]; do
  case $1 in
    -I|-D|-U|-include|-isystem) flags+=("$1" "$2"); shift ;;
    -L) folders+=("$2"); shift ;;
    -L*) folders+=("${1#-L}") ;;
    -l) whole+=("-l$2"); shift ;;
    -l*|*.a|*.o|-Wl,--whole-archive|-Wl,--no-whole-archive) whole+=("${1#-Wl,}") ;;
    # The compiler of the kit leaves out a run path in this form, which is the usual one, and takes it in the other.
    -Wl,-rpath,*) link+=("-Wl,--rpath=${1#-Wl,-rpath,}") ;;
    -Wl,*.so|*.so) link+=("${1#-Wl,}") ;;
    -Wl,*) link+=("$1") ;;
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
    # A last call that hands on a struct by value would read it in a frame that is given back: port/build.sh says more.
    *) cxx=yes; orivon-c++ -O2 -fno-optimize-sibling-calls -c "$s" -o "$o" -I"$include" -I"$include/linux" ${flags[@]+"${flags[@]}"} ;;
  esac
  objects+=("$o")
done
# A library named by -l is a shared one where its file is there, as for every linker; the C library's parts are Java's.
parts=() shared=()
for l in ${whole[@]+"${whole[@]}"}; do
  case $l in
    -lc|-lm|-lpthread|-ldl|-lrt|-lutil) ;;
    # It asks the linker for a table that can grow, which only the last step can give.
    -lffi)
      link+=("$l")
      # What it calls is Java's (port/jit/wasmJitCalls.cpp): by the C library's own a tab hangs after some 33,000 calls, and
      # (wasmJitHost.cpp) making a callback waits longer for threads that compute.
      cat > "$tmp/ffi.c" <<'C'
#include <stdbool.h>
#include <stddef.h>
int __wrap_wasix_call_dynamic(void (*)(void), void *, size_t, void *, size_t, bool);
int wasix_call_dynamic(void (*f)(void), void *v, size_t vs, void *r, size_t rs, bool strict) { return __wrap_wasix_call_dynamic(f, v, vs, r, rs, strict); }
int __wrap_wasix_closure_allocate(void *);
int __wrap_wasix_closure_free(void (*)(void));
int __wrap_wasix_closure_prepare(void (*)(void), void (*)(void), const void *, size_t, const void *, size_t, void *);
int wasix_closure_allocate(void *closure) { return __wrap_wasix_closure_allocate(closure); }
int wasix_closure_free(void (*closure)(void)) { return __wrap_wasix_closure_free(closure); }
int wasix_closure_prepare(void (*f)(void), void (*closure)(void), const void *a, size_t as, const void *r, size_t rs, void *data) { return __wrap_wasix_closure_prepare(f, closure, a, as, r, rs, data); }
C
      orivon-cc -O2 -c "$tmp/ffi.c" -o "$tmp/ffi.o"; objects+=("$tmp/ffi.o") ;;
    -l*)
      file=
      for f in ${folders[@]+"${folders[@]}"}; do [ ! -f "$f/lib${l#-l}.so" ] || { file=$f/lib${l#-l}.so; break; }; done
      if [ -n "$file" ]; then shared+=("$file") link+=("$l"); else parts+=("$l"); fi ;;
    *) parts+=("$l") ;;
  esac
done
for l in ${link[@]+"${link[@]}"}; do case $l in -*) ;; *.so) shared+=("$l") ;; esac; done
[ $cxx = no ] || parts+=(-lc++ -lc++abi -lunwind)
search=(); for f in ${folders[@]+"${folders[@]}"}; do search+=("-L$f"); done
kit=$(dirname "$(readlink -f "$(command -v orivon-cc)")")/..
"$kit/toolchain/llvm/bin/wasm-ld" -r "${objects[@]}" ${search[@]+"${search[@]}"} "-L$kit/sysroots/sysroot-exnref-ehpic/lib/wasm32-wasi" ${parts[@]+"${parts[@]}"} -o "$tmp/all.o"
node "$here/own-functions.mjs" "$tmp/all.o" ${shared[@]+"${shared[@]}"}
# LOOKED_UP=no leaves it out, for a test of what a library made without this script meets.
[ "${LOOKED_UP:-}" = no ] || node "$here/looked-up.mjs" "$tmp/all.o" > "$tmp/looked-up.c"
touch "$tmp/looked-up.c"; orivon-cc -O2 -c "$tmp/looked-up.c" -o "$tmp/looked-up.o"
orivon-cc -shared "$tmp/all.o" "$tmp/looked-up.o" ${search[@]+"${search[@]}"} ${link[@]+"${link[@]}"} -o "$out"
echo "jni-lib.sh: $out"
