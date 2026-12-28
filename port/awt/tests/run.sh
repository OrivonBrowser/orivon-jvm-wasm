#!/bin/bash
# run.sh: the pictures and letters of java.desktop's C libraries, on Orivon's WASIX host and on this machine.
# The wasm programs are linked against the static libraries of the build; the native ones are compiled from
# the same files with the same flags. Both print numbers of the decoded bytes, which have to be equal.
#
#   JV_ROOT  the build (java.desktop-static-libs and java.base-static-libs made); SHIM  the host
#   KIT      the compiler kit
set -euo pipefail
: "${JV_ROOT:?}" "${SHIM:?}" "${KIT:?}"
export PATH="$KIT/bin:$PATH" ORIVON_BUILD=eh
here=$(cd "$(dirname "$0")" && pwd)
natives="$JV_ROOT/build/support/native"
src="$JV_ROOT/jdksrc/src/java.desktop/share/native"
zip="$JV_ROOT/jdksrc/src/java.base/share/native/libzip/zlib"
out=$(mktemp -d /tmp/pictures.XXXXXX)
trap 'rm -rf "$out"' EXIT
mkdir "$out"/{data,native,wasm}
env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS "$JV_ROOT/bootjdk/bin/javac" -d "$out/java" "$here/Pictures.java"
env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS "$JV_ROOT/bootjdk/bin/java" -Djava.awt.headless=true -cp "$out/java" Pictures "$out/data"
cp "$JV_ROOT/fonts/ttf/DejaVuSans.ttf" "$out/data/"

# native <name> <folder of the wasm objects> <pattern>...: the same files compiled by this machine's compiler.
native() {
  local name=$1 dir=$2 objs=() pattern c
  shift 2
  mkdir -p "$out/native/obj-$name"
  for pattern; do
    for c in "$dir"/$pattern.o.cmdline; do
      local o="$out/native/obj-$name/$(basename "${c%.o.cmdline}").o"
      local line; line=$(sed -e "s|^.*orivon-cc |clang -w |" -e "s| -o [^ ]*\.o | -o $o |" -e 's| -MMD -MF [^ ]*| |g' "$c")
      eval "$line" || { echo "native compile of $c failed" >&2; exit 1; }
      objs+=("$o")
    done
  done
  ar rcs "$out/native/lib$name.a" "${objs[@]}"
}
native jpeg "$natives/java.desktop/libjavajpeg/static" 'j[!a]*'
native png "$natives/java.desktop/libsplashscreen/static" 'png*'
native freetype "$natives/java.desktop/libfreetype/static" '*'
native zlib "$natives/java.base/libzip/static" zadler32 zcrc32 inffast inflate inftrees zutil

wasm=(orivon-cc -O2 -pthread -I "$here")
host=(clang -O2 -pthread -I "$here")
jpeg=(-I "$src/libjavajpeg")
png=(-I "$src/libsplashscreen/libpng" -I "$zip")
ft=(-I "$src/libfreetype/include")
"${wasm[@]}" "${jpeg[@]}" "$here/jpeg.c" "$natives/java.desktop/libjavajpeg/static/libjavajpeg.a" -o "$out/wasm/jpeg.wasm" -lm
"${host[@]}" "${jpeg[@]}" "$here/jpeg.c" "$out/native/libjpeg.a" -o "$out/native/jpeg" -lm
"${wasm[@]}" "${png[@]}" "$here/png.c" "$natives/java.desktop/libsplashscreen/static/libsplashscreen.a" \
  "$natives/java.base/libzip/static/libzip.a" -o "$out/wasm/png.wasm" -lm
"${host[@]}" "${png[@]}" "$here/png.c" "$out/native/libpng.a" "$out/native/libzlib.a" -o "$out/native/png" -lm
"${wasm[@]}" "${ft[@]}" "$here/letters.c" "$natives/java.desktop/libfreetype/static/libfreetype.a" -o "$out/wasm/letters.wasm" -lm
"${host[@]}" "${ft[@]}" "$here/letters.c" "$out/native/libfreetype.a" -o "$out/native/letters" -lm

cd "$out/data"
jpgs=(plain.jpg progressive.jpg broken-start.jpg cut.jpg)
pngs=(plain.png interlaced.png broken-crc.png cut.png)
on_host() { node --experimental-wasm-exnref "$SHIM/scripts/wasix-run.mjs" --dir "$out/data" "$@"; }
{ ../native/jpeg "${jpgs[@]}"; ../native/png "${pngs[@]}"; ../native/letters DejaVuSans.ttf; } > "$out/native.txt"
{ on_host "$out/wasm/jpeg.wasm" "${jpgs[@]/#/\/}"; on_host "$out/wasm/png.wasm" "${pngs[@]/#/\/}"
  on_host "$out/wasm/letters.wasm" /DejaVuSans.ttf; } > "$out/wasm.txt"
cat "$out/wasm.txt"
if diff "$out/native.txt" "$out/wasm.txt"; then echo "SAME: $(wc -l < "$out/wasm.txt") lines, the host and this machine"; else echo DIFFERENT; exit 1; fi
ls -l "$out"/wasm/*.wasm | awk '{sub(".*/", "", $9); print "program", $9, $5, "bytes"}'
