#!/usr/bin/env bash
# build.sh <out.so>: zstd-jni's native library (its .c files and Zstandard, which it carries) for this Java.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); . "$here/../fetch-source.sh"
out=$(realpath -m "$1")
get zstd-jni https://github.com/luben/zstd-jni/archive/refs/tags/v1.5.6-9.tar.gz 4ff0852273a5f166cd81a3846f96e99c87470b0a4361cc4bf3b4b3249234edcb
N=$src/zstd-jni/src/main/native
"$here/../../../scripts/jni-lib.sh" "$out" "$N"/*.c "$N"/common/*.c "$N"/compress/*.c "$N"/decompress/*.c "$N"/dictBuilder/*.c \
  -I"$N" -I"$N/common" -DZSTD_LEGACY_SUPPORT=0 -DZSTD_MULTITHREAD=1 -DZSTD_DISABLE_ASM=1 -pthread
