#!/usr/bin/env bash
# build.sh <out.so>: jansi's native library for this Java.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); . "$here/../fetch-source.sh"
out=$(realpath -m "$1")
get jansi https://github.com/fusesource/jansi/archive/refs/tags/jansi-2.4.1.tar.gz d992c07f17fc2937f7ef0579c6386457a476ef93b1e81778b427c09318a70833
# struct termios names its speeds __c_ispeed and __c_ospeed in this C library, as in musl.
"$here/../../../scripts/jni-lib.sh" "$out" "$src"/jansi/src/main/native/*.c -I"$src/jansi/src/main/native" -D__linux__ -Dc_ispeed=__c_ispeed -Dc_ospeed=__c_ospeed
