#!/bin/bash
# save-patch.sh <source> <number> "<subject>": keeps what changed in $JV_ROOT/<source> since its last saved patch as patches/<openjdk|openjfx>/<number>-<subject>.patch.
# The first call for a source needs `save-patch.sh --base <source>` run right after sources.sh.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd); D=${JV_ROOT:?}
g () { git -C "$D/$S" -c user.name=Orivon -c user.email=noreply@orivon.dev -c core.autocrlf=false -c gc.auto=0 "$@"; }
if [ "$1" = --base ]; then S=$2; [ -d "$D/$S/.git" ] || { g init -q; g add -A -f .; g commit -qm base; }; echo "base of $S"; exit 0; fi
S=$1; case $S in jdksrc) to=openjdk ;; jfxsrc) to=openjfx ;; *) echo "no source $S" >&2; exit 2 ;; esac
f=$R/patches/$to/$2-$(echo "$3" | tr 'A-Z ' 'a-z-' | tr -cd 'a-z0-9-' | cut -c1-60).patch
# port/build.sh copies port/jit and port/awt into the tree: they are kept there, not in a patch.
g add -A -f . ':!src/hotspot/cpu/zero/wasmJit*' ':!src/java.desktop/orivon' ':!src/java.desktop/linux/data/fontconfig' ':!.patched'; g diff --cached --quiet && { echo "nothing changed in $S"; exit 0; }
g diff --cached --binary > "$f"; g commit -qm "$2 $3"
# sources.sh finds it applied here.
echo "$(sha256sum < "$f" | cut -d' ' -f1)  $(basename "$f")" >> "$D/$S/.patched"; echo "$f"
