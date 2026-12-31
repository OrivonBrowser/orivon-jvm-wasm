#!/usr/bin/env bash
# Build OpenJDK for wasm32 on Orivon's WASIX host, with OpenJDK's own configure + make.
#
#   JV_ROOT   sources and builds (scripts/sources.sh); what is not set below comes from it
#   KIT       the compiler kit orivon-wasix (bin/orivon-cc ...); without it, the orivon-cc on PATH
#   JDKSRC    patched OpenJDK source tree                    ($JV_ROOT/jdksrc)
#   BUILDDIR  output directory, reused across runs           ($JV_ROOT/build)
#   BOOTJDK   a JDK of the same release                      ($JV_ROOT/bootjdk)
#   HOSTBUILDDIR  output of the native build of the same source ($JV_ROOT/host)
#   BUILD_JDK the JDK that runs build tools: $HOSTBUILDDIR/images/jdk if it is there, else BOOTJDK.
#             jlink and jmod link only a java.base whose release string is their own: an image
#             (static-jdk-image) needs the native build, everything before that does not.
#   JAVAFX    where `javafx` puts JavaFX ($JV_ROOT/javafx); its library is linked in once it is there
#   JVM_PORT_LIBS  static libraries to link in ($JAVAFX/libjavafx.a, if it is there; empty for none)
#   FONTS     the DejaVu fonts, or their release with ttf/ in it ($JV_ROOT/fonts)
#   LIBFFI    libffi prefix (include/, lib/libffi.a); without it, the kit's own
#   BUILD_CC / BUILD_CXX  native C/C++ compilers for build tools
#   JVM_PORT_LDFLAGS  link settings for the java launcher
#   DEBUG_LEVEL  release, or fastdebug: HotSpot with its own checks (assert, the verifiers), which has its own BUILDDIR (JV_ROOT/build-fastdebug)
#
# usage: build.sh [host|configure|javafx|make <targets...>|all]
set -euo pipefail

if [[ -n "${JV_ROOT:-}" ]]; then
  : "${JDKSRC:=$JV_ROOT/jdksrc}" "${BUILDDIR:=$JV_ROOT/build$([[ ${ORIVON_BUILD:-eh} == eh ]] || echo "-$ORIVON_BUILD")$([[ ${DEBUG_LEVEL:-release} == release ]] || echo "-$DEBUG_LEVEL")}" "${BOOTJDK:=$JV_ROOT/bootjdk}" "${HOSTBUILDDIR:=$JV_ROOT/host}"
fi
: "${JDKSRC:?}" "${BOOTJDK:?}"
if [[ -z "${BUILD_JDK:-}" ]]; then
  BUILD_JDK=$BOOTJDK; [[ ! -x "${HOSTBUILDDIR:-/none}/images/jdk/bin/java" ]] || BUILD_JDK=$HOSTBUILDDIR/images/jdk
fi
: "${BUILD_CC:=clang}" "${BUILD_CXX:=clang++}" "${JOBS:=$(getconf _NPROCESSORS_ONLN)}"
PORT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
[[ -z "${KIT:-}" ]] || export PATH="$KIT/bin:$PATH"
# Every object of one program is of one build of the kit. "eh" loads no library: JNI goes by a table.
# "pic" can dlopen the libraries a jar brings along; it has its own BUILDDIR (JV_ROOT/build-pic).
: "${ORIVON_BUILD:=eh}"
export ORIVON_BUILD
# configure stops at the line a java prints when it is given options by the environment.
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS CLASSPATH
# Read by make/StaticLibs.gmk for the launcher's link.
export JVM_PORT_DIR="$PORT"
# Objects of one build of the kit only, so each build has its own JavaFX.
JAVAFX=${JAVAFX:-${JV_ROOT:+$JV_ROOT/javafx$([[ ${ORIVON_BUILD:-eh} == eh ]] || echo "-$ORIVON_BUILD")}}
[[ -n "${JVM_PORT_LIBS+set}" || ! -f "$JAVAFX/libjavafx.a" ]] || JVM_PORT_LIBS=$JAVAFX/libjavafx.a
export JVM_PORT_LIBS="${JVM_PORT_LIBS:-}"
# The C stack lies below the data, so that running out of it traps. libffi's closures and code made
# at run time (orivon_32v1) need the table to grow and to be seen from outside, and __stack_pointer.
# A program that loads libraries is given its table by the host, so it exports none and names no stack pointer; its
# loader is the C library's, with port/gen_dlfcn.py in front of it for the program's own names.
if [[ $ORIVON_BUILD == pic ]]; then
  table="-Wl,--wrap=dlopen -Wl,--wrap=dlsym -Wl,--wrap=dlclose"
else
  table="-Wl,--growable-table -Wl,--export-table -Wl,--export=__stack_pointer"
  # Only what the host asks for by name is exported beside: the kit's compiler exports every function else, some 1,600,
  # and each thread that starts makes an object for every one of them.
  table+=" -Wl,--no-export-dynamic -Wl,--export-if-defined=__cpp_exception -Wl,--export-if-defined=__c_longjmp -Wl,--export-if-defined=__sig_call_on"
fi
# Calls through libffi go to jit/wasmJitCalls.cpp.
table+=" -Wl,--wrap=wasix_call_dynamic"
# And what waits for every thread, to wasmJitHost.cpp, which sees to it that they are heard.
table+=" -Wl,--wrap=wasix_closure_allocate -Wl,--wrap=wasix_closure_prepare -Wl,--wrap=wasix_closure_free"
export JVM_PORT_LDFLAGS="${JVM_PORT_LDFLAGS:--O2 -Wl,-z,stack-size=8388608 -Wl,--max-memory=4294967296 $table}"

# Shared by the host and wasm builds so their release strings match, and
# reproducible: no user or checkout name, no wall-clock date.
COMMON_FLAGS=(
  --with-boot-jdk="$BOOTJDK"
  --with-version-pre= --with-version-opt=
  --with-source-date=version
  --with-debug-level=release --with-native-debug-symbols=none
  --disable-warnings-as-errors
  --disable-precompiled-headers --disable-ccache
  # The javac server logs into the source tree (make/server.log.N), and would go on
  # running after the build.
  --disable-javac-server
)

do_host() {
  : "${HOSTBUILDDIR:?}"
  mkdir -p "$HOSTBUILDDIR"
  cd "$HOSTBUILDDIR"
  bash "$JDKSRC/configure" "${COMMON_FLAGS[@]}" --with-toolchain-type=clang \
    CC="$BUILD_CC" CXX="$BUILD_CXX"
  make JOBS="$JOBS" jdk-image
}

# Only what changed, so that make sees no more than that.
copy_jit() {
  local f; for f in "$PORT"/jit/*; do cmp -s "$f" "$JDKSRC/src/hotspot/cpu/zero/${f##*/}" || cp "$f" "$JDKSRC/src/hotspot/cpu/zero/"; done
}

# AWT for the page, and its fonts: java.desktop/orivon (port/awt/install.py), which also writes only what changed.
copy_awt() {
  local fonts=${FONTS:-${JV_ROOT:?}/fonts}; [[ ! -d "$fonts/ttf" ]] || fonts=$fonts/ttf
  python3 -I "$PORT/awt/install.py" "$JDKSRC" "$fonts"
}

# The kit has no strip and no objcopy, and nothing here has debug symbols to take out: `true` stands for both.
do_configure() {
  : "${BUILDDIR:?}"
  local ffi kitffi
  if [[ -n "${LIBFFI:-}" ]]; then ffi=(--with-libffi="$LIBFFI"); else
    # The library the kit links by itself. Its headers are named, or configure looks for the machine's.
    kitffi=$(cd "$(dirname "$(command -v orivon-cc)")/../sysroots/sysroot-exnref-$([[ $ORIVON_BUILD == eh ]] && echo eh || echo ehpic)" && pwd)
    ffi=(--with-libffi-lib="$kitffi/lib/wasm32-wasi" --with-libffi-include="$kitffi/include")
  fi
  # Without the second, the kit's clang drops a loop with no end that only stores to plain memory, and runs what stands after it
  # (notes/host-faults/endless-loop.c).
  local own="-pthread -fno-finite-loops"
  # The kit compiles C++ with WebAssembly's tail calls (for coroutines), and its clang then makes one of a last call that hands on a
  # struct by value: the callee reads it in a frame that is given back (tests/jni/CppLastCall). Without this no call is one unless it asks to be.
  local own_cxx="$own -fno-optimize-sibling-calls"
  copy_jit; copy_awt
  mkdir -p "$BUILDDIR"
  cd "$BUILDDIR"
  bash "$JDKSRC/configure" "${COMMON_FLAGS[@]}" \
    --with-build-jdk="$BUILD_JDK" \
    --openjdk-target=wasm32-orivon-linux-musl \
    --with-jvm-variants=zero \
    --with-jvm-features=-jfr,-cds,-dtrace \
    --with-toolchain-type=clang \
    --enable-headless-only \
    --with-freetype=bundled --with-zlib=bundled --with-libpng=bundled \
    --with-libjpeg=bundled --with-giflib=bundled --with-lcms=bundled \
    --with-harfbuzz=bundled \
    "${ffi[@]}" \
    --with-extra-cflags="$own" \
    --with-extra-cxxflags="$own_cxx" \
    --with-extra-ldflags=-pthread \
    --with-debug-level="${DEBUG_LEVEL:-release}" \
    CC=orivon-cc CXX=orivon-c++ AR=orivon-ar \
    NM=orivon-nm OBJDUMP=orivon-objdump STRIP=true OBJCOPY=true \
    BUILD_CC="$BUILD_CC" BUILD_CXX="$BUILD_CXX"
}

do_make() {
  copy_jit; copy_awt
  cd "$BUILDDIR"
  make JOBS="$JOBS" "$@"
}

# JavaFX with the desktop JDK and the kit; nothing when it is made already from the same sources.
do_javafx() {
  local from
  from=$( (cd "$PORT" && find javafx awt/java.desktop/orivon/classes/sun/awt/wasm/WasmDisplay.java -type f -exec sha256sum {} +; cat "$JV_ROOT/jfxsrc/.patched") | sort | sha256sum)
  [[ "$(cat "$JAVAFX/.made-from" 2> /dev/null)" != "$from" ]] || { echo "build.sh: JavaFX is made"; return 0; }
  JFXSRC=$JV_ROOT/jfxsrc JDKSRC=$JDKSRC BOOTJDK=$BOOTJDK ANTLR=$JV_ROOT/antlr4.jar OUT=$JAVAFX JOBS=$JOBS bash "$PORT/javafx/build.sh"
  echo "$from" > "$JAVAFX/.made-from"
}

case "${1:-all}" in
  host) do_host ;;
  configure) do_configure ;;
  javafx) do_javafx ;;
  make) shift; do_make "$@" ;;
  all) do_host && do_configure && do_make static-jdk-image ;;
  *) echo "usage: $0 [host|configure|javafx|make <targets...>|all]" >&2; exit 2 ;;
esac
