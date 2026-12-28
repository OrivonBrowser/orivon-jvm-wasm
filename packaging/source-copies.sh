#!/bin/bash
# source-copies.sh <folder of the compiler kit> <folder>: copies of the sources java.wasm is built from, which a release of the program
# carries beside it: the archives deps.json pins, checked by their hashes, and the source of the kit's C library at the commits the
# kit's VERSION names. What this project adds is the release's own source.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd); KIT=${1:?the compiler kit, unpacked}; OUT=${2:?a folder}; mkdir -p "$OUT"
pin () { python3 -I -c 'import json,sys; print(json.load(open(sys.argv[1]))["sources"][sys.argv[2]][sys.argv[3]])' "$R/deps.json" "$1" "$2"; }
said () { sed -n "s/^$1 .* \([0-9a-f]\{40\}\)\$/\1/p" "$KIT/VERSION"; }
get () { curl -sSfL --retry 4 -m 1800 "$2" -o "$OUT/$1"; }
get openjdk-27.0.1.1.tar.gz "$(pin jdksrc url)" & get openjfx-27.tar.gz "$(pin jfxsrc url)" & get dejavu-fonts-2.37.tgz "$(pin fonts url)" &
get orivon-bare-wasm.tar.gz "https://github.com/OrivonBrowser/orivon-bare-wasm/archive/$(said source).tar.gz" &
get wasix-libc.tar.gz "https://github.com/wasix-org/wasix-libc/archive/$(said wasix-libc).tar.gz" & wait
cd "$OUT"
printf '%s  %s\n' "$(pin jdksrc sha256)" openjdk-27.0.1.1.tar.gz "$(pin jfxsrc sha256)" openjfx-27.tar.gz "$(pin fonts sha256)" dejavu-fonts-2.37.tgz | sha256sum -c
gzip -t orivon-bare-wasm.tar.gz wasix-libc.tar.gz
sha256sum ./*.tar.gz ./*.tgz | sed 's|\./||' > SOURCES.sha256
