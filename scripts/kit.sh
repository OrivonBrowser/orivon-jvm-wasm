#!/bin/bash
# kit.sh pack <root> <out folder> | unpack <folder of parts> <root>: a finished build tree, carried to another machine and another path, where `make` goes on from it.
# A build compares file times and holds its own path in thousands of text files: tar keeps the times, and unpack rewrites the path and then gives each file its time back.
# It carries jdksrc, build and libffi (and host's image, where there); unpack then runs sources.sh, which fetches what else is pinned and applies the patches
# made since the kit was packed, and compiler.sh, which unpacks the compiler (KIT_ARCHIVE) into the root. Parts are under 95 MB, as a git repository takes them.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd)
case ${1:-} in
  pack)
    root=$(realpath "$2"); out=$3; mkdir -p "$out"; rm -f "$out"/kit.*; cd "$root"
    parts=(); for d in jdksrc build libffi host/images/jdk; do [ -e "$d" ] && parts+=("$d"); done
    printf '%s\n' "$root" > .kit-root
    # What a build leaves for its own look back, never for the next one.
    # Of OpenJDK's tests, those tests/jtreg/run.py takes; no build reads any.
    leave=(jdksrc/.git '*/failure-logs' 'build/make-support/*.log' 'build/*.log' build/orivon-image build/orivon-dist host/images/jdk/jmods)
    for d in jdksrc/test/* jdksrc/test/{jdk,hotspot,hotspot/jtreg}/*; do
      case $d in jdksrc/test/jdk | jdksrc/test/lib | jdksrc/test/hotspot | jdksrc/test/hotspot/jtreg | jdksrc/test/jdk/java | jdksrc/test/hotspot/jtreg/runtime) ;;
        *) [ -d "$d" ] && leave+=("$d") ;; esac
    done
    # posix: the default format cuts a file's time to whole seconds.
    tar -c --format=posix --pax-option=delete=atime,delete=ctime "${leave[@]/#/--exclude=}" .kit-root "${parts[@]}" | zstd -q -T0 -10 --long=27 | split -b 90M -d -a 2 - "$out/kit."
    (cd "$out" && sha256sum kit.* > SHA256SUMS); du -sh "$out" | cut -f1 ;;
  unpack)
    from=$(realpath "$2"); root=$3; mkdir -p "$root"; root=$(realpath "$root"); (cd "$from" && sha256sum -c --quiet SHA256SUMS)
    cat "$from"/kit.[0-9][0-9] | zstd -q -d --long=27 | tar -x -C "$root"
    old=$(cat "$root/.kit-root")
    python3 -I - "$old" "$root" <<'PY'
import os, re, sys
from concurrent.futures import ThreadPoolExecutor
old, new = (os.fsencode(p) for p in sys.argv[1:3])
# The compiler the tree was configured with, which may have stood outside it: here it is the one compiler.sh unpacks below the root.
KIT = os.path.join(new, b'orivon-wasix')
found = re.search(rb'(/[^\s:=]+)/bin/orivon-cc(?![\w.-])', open(os.path.join(new, b'build/spec.gmk'), 'rb').read())
packed_kit = found.group(1) if found else KIT
# The longer one first: the compiler may stand below the old root.
THERE = re.compile(rb'(?:(' + re.escape(packed_kit) + rb')|' + re.escape(old) + rb')(?![\w.-])')
# configure writes down the rm it finds, and one that guards a machine stands in a folder no other has: by name, each machine's first in PATH.
GUARD_RM = re.compile(rb'(?:/[\w.-]+)+/rm-guard/[\w/]+/rm(?![\w.-])')
TEXT_LIMIT = 64 << 20
def files():
    for top in (b'build', b'libffi', b'host'):
        for folder, _, names in os.walk(os.path.join(new, top)):
            for name in names: yield os.path.join(folder, name)
def change(path):
    if os.path.islink(path):
        to = os.readlink(path)
        if to.startswith(old): os.unlink(path); os.symlink(new + to[len(old):], path)
        return 0
    st = os.stat(path)
    if st.st_size > TEXT_LIMIT: return 0
    with open(path, 'rb') as f: data = f.read()
    # A binary holds the path only in messages: its length cannot change, so it is left.
    if (old not in data and packed_kit not in data and b'/rm-guard/' not in data) or b'\0' in data: return 0
    with open(path, 'wb') as f: f.write(GUARD_RM.sub(b'rm', THERE.sub(lambda m: KIT if m.group(1) else new, data)))
    os.utime(path, ns=(st.st_atime_ns, st.st_mtime_ns)); return 1
with ThreadPoolExecutor(8) as pool: print('kit: the path changed in', sum(pool.map(change, files())), 'files')
PY
    # Every pinned source comes from its address, held to its hash: a JDK this machine has says of itself which one it is, and no more.
    bash "$R/scripts/sources.sh" "$root"
    bash "$R/scripts/compiler.sh" "$root/orivon-wasix"
    echo "kit: ready in $root" ;;
  *) echo "kit.sh pack <root> <out folder> | unpack <folder of parts> <root>" >&2; exit 2 ;;
esac
