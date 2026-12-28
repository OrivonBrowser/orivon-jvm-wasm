#!/bin/bash
# sources.sh [<folder>]: fetches every pinned source into <folder> (default: $JV_ROOT) and applies patches/. Running it again does nothing.
# The folder's path is part of the build (configure writes it down), so the kit is only good at the path it was made at.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd); D=${1:-${JV_ROOT:?}}; mkdir -p "$D"
get () { # get <name> <url> <sha256>: a tar.gz without its first folder
  [ -e "$D/$1/.fetched" ] && return 0
  local f; f=$(mktemp "$D/.$1.XXXX"); curl -sSfL --retry 4 --retry-delay 2 -m 900 "$2" -o "$f"
  echo "$3  $f" | sha256sum -c --quiet || { echo "sources: $1 is not the pinned file" >&2; exit 1; }
  rm -rf "$D/$1"; mkdir -p "$D/$1"; tar xzf "$f" -C "$D/$1" --strip-components=1; rm -f "$f"; touch "$D/$1/.fetched"; echo "sources: $1"
}
pin () { python3 -I -c 'import json,sys; print(json.load(open(sys.argv[1]))["sources"][sys.argv[2]][sys.argv[3]])' "$R/deps.json" "$1" "$2"; }
for name in bootjdk jdksrc jfxsrc libffi fonts; do get $name "$(pin $name url)" "$(pin $name sha256)" & done
wait
for name in bootjdk jdksrc jfxsrc libffi fonts; do [ -e "$D/$name/.fetched" ] || { echo "sources: $name is missing" >&2; exit 1; }; done
# .patched lists what a tree has: an unpacked kit takes the patches made since it was packed, and no more.
patches () { # patches <source> <folder of patches>
  local p name sum had new=0 list=$D/$1/.patched; touch "$list"
  for p in "$R"/patches/$2/*.patch; do
    name=$(basename "$p"); sum=$(sha256sum < "$p" | cut -d' ' -f1); had=$(sed -n "s/  $name\$//p" "$list")
    [ "$had" = "$sum" ] && continue
    [ -z "$had" ] || { echo "sources: $name is not the one $D/$1 was patched with: begin from clean sources" >&2; exit 1; }
    patch -d "$D/$1" -p1 -s --no-backup-if-mismatch < "$p" || { echo "sources: $p does not apply" >&2; exit 1; }
    echo "$sum  $name" >> "$list"; new=$((new + 1))
  done
  [ $new = 0 ] || echo "sources: $new patches applied to $1"
}
patches jdksrc openjdk; patches jfxsrc openjfx
# Only JavaFX's build runs it, and Maven's server turns a busy network away for a while: the rest does not wait for it.
[ -e "$D/antlr4.jar" ] || { curl -sSfL --retry 1 -m 300 "$(pin antlr4 url)" -o "$D/antlr4.jar.new" && echo "$(pin antlr4 sha256)  $D/antlr4.jar.new" | sha256sum -c --quiet && mv "$D/antlr4.jar.new" "$D/antlr4.jar"; } ||
  echo "sources: NO antlr4.jar, which JavaFX's build needs: run this again before it" >&2
echo "sources: ready in $D"
