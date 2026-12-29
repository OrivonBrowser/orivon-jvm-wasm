#!/usr/bin/env bash
# again.sh <set of options> <from>-<to> <minutes>: one batch of random programs again and again, for a fault that comes once in many runs. fuzz.sh
# holds the batch to desktop Java first; each later run is held to those answers. A run that ends otherwise is kept whole in $AGAIN_OUT, with the
# virtual machine's own report (hs_err), and said on standard output. Exit 0 whatever was found. In Node, or in a tab with LAUNCH_TAB=1.
#   What fuzz.sh asks for (JAVA_ROOT, FUZZ_BUILD below it, FUZZ_CMD), JOBS (3) at once, AGAIN_OPTIONS: more options for Java
set -u
here=$(cd "$(dirname "$0")" && pwd); set_=${1:?a set of options, as FuzzRun.CONFIGS names it} range=${2:?from-to} minutes=${3:?minutes}
: "${FUZZ_BUILD:?}" "${FUZZ_CMD:?}"; out=${AGAIN_OUT:-$FUZZ_BUILD/again}; mkdir -p "$out"; out=$(cd "$out" && pwd)
FUZZ_CONFIGS=$set_ FUZZ_JOBS=${JOBS:-3} FUZZ_KEEP=1 bash "$here/fuzz.sh" "$range" > "$out/first.log" 2>&1; tail -4 "$out/first.log"
B=$(cd "$FUZZ_BUILD" && pwd); classes=$B/classes; [ -d "$classes" ] || { echo "again.sh: no $classes"; exit 0; }
mapfile -t progs < <(for i in $(seq "${range%-*}" "${range#*-}"); do [ -f "$classes/F$i.class" ] && echo "F$i"; done)
opts=$(sed -n "s/.*CONFIGS.put(\"$set_\", at(\([0-9]*\), \([0-9]*\)) + \"\([^\"]*\)\").*/-XX:WasmJITCallThreshold=\1 -XX:WasmJITLoopThreshold=\2 \3/p" "$here/FuzzRun.java")
[ -n "$opts" ] || { echo "again.sh: no set of options is called $set_"; exit 0; }
echo "again: ${progs[*]} with $opts ${AGAIN_OPTIONS:-}"
end=$((SECONDS + minutes * 60))
one () { # one <number of the taker>
  local n=0 bad=0 d
  while [ $SECONDS -lt $end ]; do
    n=$((n + 1)); d=$out/$1-$n; mkdir -p "$d"
    # shellcheck disable=SC2086
    $FUZZ_CMD -XX:+IgnoreUnrecognizedVMOptions $opts ${AGAIN_OPTIONS:-} "-XX:ErrorFile=$B/hs-$1-$n.log" --add-exports java.base/jdk.internal.misc=ALL-UNNAMED -Duser.language=en -Duser.country=US \
      -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dfuzz.strict=false -cp "$classes" Rt run "${progs[@]}" > "$d/out" 2> "$d/err" < /dev/null
    echo $? > "$d/status"
    if [ "$(tail -1 "$d/out")" = end ]; then
      grep -a -v '^#' "$d/out" | sort > "$d/lines"
      [ -e "$out/right" ] || { ln "$d/lines" "$out/right" 2> /dev/null; }
      cmp -s "$d/lines" "$out/right" && { rm -rf "$d"; continue; }
      echo "AGAIN differ: run $1-$n: $(diff "$out/right" "$d/lines" | head -4 | tr '\n' ' ')"
    else
      [ -e "$B/hs-$1-$n.log" ] && mv "$B/hs-$1-$n.log" "$d/hs_err.log"
      echo "AGAIN died: run $1-$n, exit $(cat "$d/status"), after $(grep -a -c . "$d/out") lines: $(grep -a -vE '^\s*$|^#\s*$' "$d/err" | head -6 | cut -c1-200 | tr '\n' '|')"
    fi
    bad=$((bad + 1)); [ $bad -lt 12 ] || break
  done
  echo "AGAIN taker $1: $n runs, $bad bad"
}
for i in $(seq "${JOBS:-3}"); do one "$i" & done; wait
