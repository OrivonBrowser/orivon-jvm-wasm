#!/bin/bash
# compiler.sh <folder>: the compiler kit that deps.json pins, unpacked into <folder>, which nothing else may write in. dist.sh builds with this one and no other:
# its libraries are linked into java.wasm, and SOURCE.txt tells every visitor of a site which kit that was.
# KIT_ARCHIVE is the kit's archive as its release has it. It is held to the pinned SHA-256 before anything of it is unpacked; what
# orivon-setup then fetches is held to the hashes inside the archive. Run again it takes the folder as it is, once every file still has the hash it was unpacked with.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd); D=${1:?usage: compiler.sh <folder>}
pin () { python3 -I -c 'import json,sys; print(json.load(open(sys.argv[1]))["kit"][sys.argv[2]])' "$R/deps.json" "$1"; }
want=$(pin sha256)
# Every file by its hash, every link by where it leads.
listed () { (cd "$D" && find . -type f ! -path ./.checked -print0 | LC_ALL=C sort -z | xargs -0 -r sha256sum | LC_ALL=C sort -k2; find . -type l -printf '%l  %p\n' | LC_ALL=C sort); }
if [ -e "$D/.checked" ] && [ "$(head -1 "$D/.checked")" = "$want" ]; then
  changed=$(diff <(tail -n +2 "$D/.checked") <(listed) | sed -n 's/^[<>] [^ ]* *//p' | sort -u | head -5) || true
  [ -z "$changed" ] || { echo "compiler.sh: the kit in $D is not as it was unpacked:" $changed "- remove that folder and build from clean sources" >&2; exit 1; }
  echo "compiler.sh: kit $(pin version), as it was unpacked"; exit 0
fi
[ -f "${KIT_ARCHIVE:-}" ] || { echo "compiler.sh: KIT_ARCHIVE names no file: $(pin url)" >&2; exit 1; }
rm -rf "$D" "$D.new"; mkdir -p "$D.new"
# The copy is what is hashed and unpacked: the archive may change between the two.
cp "$KIT_ARCHIVE" "$D.new/archive"
got=$(sha256sum < "$D.new/archive" | cut -d' ' -f1)
[ "$got" = "$want" ] || { rm -rf "$D.new"; echo "compiler.sh: $KIT_ARCHIVE is not the compiler kit deps.json pins: its SHA-256 is $got, not $want. Nothing of it was unpacked" >&2; exit 1; }
mkdir "$D.new/kit"; tar xJf "$D.new/archive" -C "$D.new/kit" --strip-components=1
"$D.new/kit/bin/orivon-setup"
mv "$D.new/kit" "$D"; rm -rf "$D.new"
{ echo "$want"; listed; } > "$D.checked"; mv "$D.checked" "$D/.checked"
echo "compiler.sh: kit $(pin version), SHA-256 $want"
