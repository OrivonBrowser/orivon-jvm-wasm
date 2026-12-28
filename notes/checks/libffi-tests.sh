#!/bin/bash
# libffi-tests.sh: libffi's own tests ($JV_ROOT/libffi/testsuite) built by the kit against the kit's libffi and run on the host ($SHIM).
# A test passes when it exits 0 and prints what its dg-output lines say. Prints the ones that do not.
set -u; : "${JV_ROOT:?}" "${SHIM:?}"; T=${1:-/tmp/libffi-tests}; mkdir -p "$T"; export T
# What configure would say of the kit.
printf '#define HAVE_ALLOCA 1\n#define HAVE_ALLOCA_H 1\n#define HAVE_LONG_DOUBLE 1\n#define SIZEOF_SIZE_T 4\n' > "$T/fficonfig.h"
one () { f=$1; n=$(basename "$(dirname "$f")").$(basename "$f"); o=$T/$n; cc=orivon-cc; case $f in *.cc) cc=orivon-c++ ;; esac
  $cc -w -O1 -I"$T" -I"$(dirname "$f")" "$f" -lffi -lm -o "$o.wasm" 2> "$o.cc" || { echo "nobuild $n: $(grep -m1 -E 'error' "$o.cc" | sed 's/.*error: //' | cut -c1-120)"; return; }
  timeout 60 node --experimental-wasm-exnref "$SHIM/scripts/wasix-run.mjs" "$o.wasm" > "$o.out" 2> "$o.err"; r=$?
  [ $r = 0 ] || { echo "exit$r $n: $(head -1 "$o.err" | cut -c1-120)"; return; }
  python3 -I - "$f" "$o.out" <<'P' && echo "pass $n" || echo "output $n"
import re,sys
want=''.join(re.findall(r'dg-output "((?:[^"\\]|\\.)*)"',open(sys.argv[1]).read()))
want=want.replace('\\\\-','-').replace('\\n','\n').replace('\\r*','\r*').replace('\\[','[').replace('\\]',']').replace('\\(','\\(')
sys.exit(0 if not want or re.search(want,open(sys.argv[2],errors='replace').read()) else 1)
P
}
export -f one
ls "$JV_ROOT"/libffi/testsuite/libffi.{call,closures,complex}/*.{c,cc} 2>/dev/null | xargs -P "${JOBS:-2}" -I{} bash -c 'one {}' > "$T/result"
echo "passed $(grep -c ^pass "$T/result") of $(wc -l < "$T/result")"; grep -v ^pass "$T/result"
