#!/bin/bash
# shared.sh <work folder> <out.so>: I2P's libjbigi.so (GMP and its jbigi.c) for a pic build of this Java. The site ships it in
# java.library.path, so nothing is linked into Java; its pinned sources are those of build.sh, which makes the static form.
# Needs the orivon-wasix kit on PATH and JNI_INCLUDE, a desktop JDK's include folder.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
: "${2:?usage: shared.sh <work folder> <out.so>}" "${JNI_INCLUDE:?set JNI_INCLUDE to <jdk>/include}"
out=$(realpath -m "$2"); mkdir -p "$1" && work=$(cd "$1" && pwd) && cd "$work"
get() { [ -f "$2" ] || curl -sSfL --retry 4 -o "$2" "$1"; echo "$3  $2" | sha256sum -c --quiet; }
get http://archive.ubuntu.com/ubuntu/pool/main/g/gmp/gmp_6.3.0+dfsg.orig.tar.xz gmp.tar.xz \
  bd2966e6d277f79328e894a5a9f3ba3fbf2ed2be81def5f48623e30c23fb1572
commit=ee032a30bed28e5c3b618cdf78e5cbce80a90a64
raw=https://raw.githubusercontent.com/i2p/i2p.i2p/$commit/core/c/jbigi/jbigi
get $raw/src/jbigi.c jbigi.c 9581f4369722fb3d9a7c5e9a7fee24e442309502803eaf685a3995831f59c6e1
get $raw/include/jbigi.h jbigi.h 3a810c0b7fad3d7b0afa7dca03e85c1ece1c0a663bbfd6c298811a87edae986b
rm -rf gmp gmp-pic && mkdir gmp gmp-pic && tar xJf gmp.tar.xz -C gmp --strip-components=1
# The copy has no doc/, which configure still expects a Makefile for.
mkdir gmp/doc && printf "all install check clean:\n" >gmp/doc/Makefile.in
# --disable-assembly: there is no WebAssembly in GMP's assembly.
(cd gmp-pic && ORIVON_BUILD=pic orivon-configure ../gmp/configure --disable-assembly --disable-shared --enable-static >configure.log 2>&1 &&
  ORIVON_BUILD=pic make -j"${JOBS:-3}" >build.log 2>&1) || { tail -20 gmp-pic/build.log gmp-pic/configure.log >&2; exit 1; }
"$here/../../../scripts/jni-lib.sh" "$out" jbigi.c -Igmp-pic -I. gmp-pic/.libs/libgmp.a
