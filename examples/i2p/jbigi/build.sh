#!/bin/bash
# build.sh <work folder>: libjbigi.a for the kit (ORIVON_BUILD as it is set, default eh): GMP, I2P's jbigi.c with its JNI
# names, and JNI_OnLoad_jbigi, by which a static JDK knows that System.loadLibrary("jbigi") is already answered. The JDK's
# link takes it as a library whose Java_* and JNI_OnLoad_* names port/gen_dlfcn.py puts in its table.
# Needs the orivon-wasix kit on PATH and JNI_INCLUDE, a JDK's include folder. Nothing is committed.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
: "${1:?usage: build.sh <work folder>}" "${JNI_INCLUDE:?set JNI_INCLUDE to <jdk>/include}"
mkdir -p "$1" && work=$(cd "$1" && pwd) && cd "$work"
get() { [ -f "$2" ] || curl -sSfL -o "$2" "$1"; echo "$3  $2" | sha256sum -c --quiet; }
# Ubuntu's copy of the GMP 6.3.0 release without the manual (gmplib.org is not reachable from every build machine).
get http://archive.ubuntu.com/ubuntu/pool/main/g/gmp/gmp_6.3.0+dfsg.orig.tar.xz gmp.tar.xz \
  bd2966e6d277f79328e894a5a9f3ba3fbf2ed2be81def5f48623e30c23fb1572
commit=ee032a30bed28e5c3b618cdf78e5cbce80a90a64
raw=https://raw.githubusercontent.com/i2p/i2p.i2p/$commit/core/c/jbigi/jbigi
get $raw/src/jbigi.c jbigi.c 9581f4369722fb3d9a7c5e9a7fee24e442309502803eaf685a3995831f59c6e1
get $raw/include/jbigi.h jbigi.h 3a810c0b7fad3d7b0afa7dca03e85c1ece1c0a663bbfd6c298811a87edae986b
rm -rf gmp gmp-build && mkdir gmp gmp-build && tar xJf gmp.tar.xz -C gmp --strip-components=1
# The copy has no doc/, which configure still expects a Makefile for.
mkdir gmp/doc && printf "all install check clean:\n" >gmp/doc/Makefile.in
cd gmp-build
# --disable-assembly: GMP's C code; there is no wasm assembly in it. The manual is not in this copy.
orivon-configure ../gmp/configure --disable-assembly --disable-shared --enable-static >configure.log 2>&1
make -j"${JOBS:-3}" >build.log 2>&1
cd "$work"
printf '#include <jni.h>\nJNIEXPORT jint JNICALL JNI_OnLoad_jbigi(JavaVM *vm, void *reserved) { (void)vm; (void)reserved; return JNI_VERSION_1_8; }\n' >onload.c
for f in jbigi onload; do
  orivon-cc -O2 -c $f.c -o $f.o -Igmp-build -I. -I"$JNI_INCLUDE" -I"$JNI_INCLUDE/linux"
done
cp gmp-build/.libs/libgmp.a libjbigi.a
orivon-ar rs libjbigi.a jbigi.o onload.o
echo "$work/libjbigi.a"
