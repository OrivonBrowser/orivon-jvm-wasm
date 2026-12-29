#!/usr/bin/env bash
# natives.sh: builds the C and C++ parts of OpenJDK's tests, for ours into /jt/native and for desktop Java into /jt/native-desktop, as
# make/test/JtregNative*.gmk names them: lib<Name>.c is a library, exe<Name>.c a program. What does not build is listed with its first
# error in native.failed and native-desktop.failed beside them. After setup.sh; needs KIT, DESKTOP_JAVA and gcc.
# Folders of the tests as arguments (hotspot/jtreg/serviceability): of these alone, in place of all three roots.
# Then `JAVA_WASM=<dist>/java-pic.wasm` for setup.sh and all.sh, which finds these folders by itself: the ordinary program loads no library.
set -u
here=$(cd "$(dirname "$0")" && pwd); repo=$(cd "$here/../../.." && pwd); : "${KIT:?}" "${DESKTOP_JAVA:?}"
T=/jt/repo/test; V=$T/hotspot/jtreg/vmTestbase; N=$V/nsk/share
inc=(-D__STDC_FORMAT_MACROS -D__STDC_LIMIT_MACROS -D__STDC_CONSTANT_MACROS -I$N/aod -I$N/gc/lock/jni -I$N/gc/lock/jniref -I$N/jdi -I$N/jni -I$N/jvmti -I$N/jvmti/agent_common
  -I$N/jvmti/aod -I$N/locks -I$N/native -I$T/lib/jdk/test/lib/jvmti -I$V/nsk/stress/jni -I$V/vm/mlvm/share -I$V/vm/share -I$T/lib/native
  -I/jt/repo/src/hotspot/share/include -I/jt/repo/src/hotspot/os/posix/include -I/jt/repo/src/java.base/share/native/libjava -I/jt/repo/src/java.base/unix/native/libjava)
export T repo KIT DESKTOP_JAVA PATH="$KIT/bin:$PATH" INC="${inc[*]}" JNI_INCLUDE=$DESKTOP_JAVA/include
mkdir -p /jt/native /jt/native-desktop
one () {
  f=$1; b=$(basename "$f"); n=${b%.*}; case $f in *.c) d=gcc k=orivon-cc ;; *) d=g++ k=orivon-c++ ;; esac
  log=$(mktemp)
  case $n in
    lib*) $d -shared -fPIC -O1 -w $INC -I"$(dirname "$f")" -I"$JNI_INCLUDE" -I"$JNI_INCLUDE/linux" "$f" -o "/jt/native-desktop/$n.so" -lpthread -ldl > "$log" 2>&1 || echo "$b $(grep -m1 -i error "$log")" >> /jt/native-desktop.failed
          bash "$repo/scripts/jni-lib.sh" "/jt/native/$n.so" "$f" -w $INC -I"$(dirname "$f")" > "$log" 2>&1 || echo "$b $(grep -m1 -i error "$log")" >> /jt/native.failed ;;
    exe*) o=${n#exe}
          $d -O1 -w $INC -I"$(dirname "$f")" -I"$JNI_INCLUDE" -I"$JNI_INCLUDE/linux" "$f" -o "/jt/native-desktop/$o" -L"$DESKTOP_JAVA/lib/server" -ljvm -lpthread -ldl > "$log" 2>&1 || echo "$b $(grep -m1 -i error "$log")" >> /jt/native-desktop.failed
          $k -O1 -w $INC -I"$(dirname "$f")" -I"$JNI_INCLUDE" -I"$JNI_INCLUDE/linux" "$f" -o "/jt/native/$o" > "$log" 2>&1 && chmod 755 "/jt/native/$o" || echo "$b $(grep -m1 -i error "$log")" >> /jt/native.failed ;;
  esac; rm -f "$log"
}
export -f one; rm -f /jt/native.failed /jt/native-desktop.failed
[ $# -gt 0 ] || set -- hotspot/jtreg jdk lib-test
find "${@/#/$T/}" \( -name 'lib*.c' -o -name 'lib*.cpp' -o -name 'exe*.c' -o -name 'exe*.cpp' \) | sort | xargs -P "${JOBS:-3}" -I{} bash -c 'one {}'
echo "natives: $(ls /jt/native | wc -l) for ours, $(wc -l < /jt/native.failed) not; $(ls /jt/native-desktop | wc -l) for desktop, $(wc -l < /jt/native-desktop.failed) not"
