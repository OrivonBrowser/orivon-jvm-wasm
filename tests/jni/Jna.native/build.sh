#!/usr/bin/env bash
# build.sh <out.so>: JNA's native library, over the libffi of the compiler kit for this Java.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); . "$here/../fetch-source.sh"
out=$(realpath -m "$1")
R=https://raw.githubusercontent.com/java-native-access/jna/5.16.0/native
get_file jna dispatch.c $R/dispatch.c 270300a79e0520a565a523e3aed3d173f44f4a1c088ec97332569d9360d612b5
get_file jna callback.c $R/callback.c cd1fe56e32686d50516d09b1b2fde28e01730dc4523c37ebdb8c2bf07258ee1e
get_file jna dispatch.h $R/dispatch.h a5b1fe67f1bd6ab411e31a5e0c109c8079cfc299fee38735d59b1b52ed6e773a
get_file jna protect.h $R/protect.h 5b5ddb946cd9a1331aabc64fb56e02b608fc0ec88e7f5ab82bf1b8440f482451
get_file jna snprintf.h $R/snprintf.h c6d2031859ea635dea0f543d435051829c4b13f921e802dd6521bb3458e350d8
get_file jna Native.java https://raw.githubusercontent.com/java-native-access/jna/5.16.0/src/com/sun/jna/Native.java 3d8a0598206583e90d76f9a3bd0c8709aed03cbc07d8520cdefd81e6535b619e
get_file jna Function.java https://raw.githubusercontent.com/java-native-access/jna/5.16.0/src/com/sun/jna/Function.java 4c76e06668b5e0ce837a896db8ce9a29034b7f845f20c27946a292330dad9f77
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT; cd "$work"
"$DESKTOP_JAVA/bin/javac" -proc:none -nowarn -Xlint:-removal -h . -d classes -cp "$here/../../jars/lib/jna-5.16.0.jar" "$src/jna/Native.java" "$src/jna/Function.java"
"$here/../../../scripts/jni-lib.sh" "$out" "$src/jna/dispatch.c" "$src/jna/callback.c" -I. -I"$src/jna" -D_REENTRANT -DNO_JAWT -DJNA_JNI_VERSION='"7.0.3"' -DCHECKSUM='"none"' -lffi
