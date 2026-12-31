#!/usr/bin/env bash
# storm.sh <k> <n>: share k (from 0) of n of the storm (storm/Storm.java): threads that at once run, compile, compile again, load and drop classes, collect,
# throw, overflow stacks and hold locks. One line a run, exit 0 whatever was found; what is not right is kept in $STORM_OUT with the virtual machine's report.
# A share is every n-th of 48 runs: each set of options with four seeds. In Node, or in a tab with LAUNCH_TAB=1. The variables are those of ../run.sh.
#   STORM_SECONDS (300) a run, STORM_THREADS (40): some 6 GB and a load of 40, so one run at a time on a machine of its own
set -u
k=${1:?k} n=${2:?n}; here=$(cd "$(dirname "$0")" && pwd)
: "${DESKTOP_JAVA:?}" "${JAVA_WASM:?}" "${JAVA_HOME_IMAGE:?}" "${SHIM:?}"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
export ORIVON_WASIX_NOTES=1 JSPAWNHELPER=${JSPAWNHELPER:-$(dirname "$JAVA_WASM")/jspawnhelper.wasm}  # the notes tell of refused code
out=${STORM_OUT:-${TMPDIR:-/tmp}/storm-out}; mkdir -p "$out"; seconds=${STORM_SECONDS:-300} threads=${STORM_THREADS:-40}
sets=("-XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1" "-XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60" "" "-XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60 -XX:WasmJITRecompileExits=2"
  "-XX:+WasmWeakMemory -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60" "-Xmn2m -XX:WasmJITRecompileExits=1" "-XX:-WasmJITInline -XX:WasmJITCallThreshold=5" "-XX:TLABSize=2k -XX:MinTLABSize=1k -XX:-ResizeTLAB -XX:WasmJITCallThreshold=20"
  "-XX:+UseParallelGC -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60" "-XX:+UseG1GC -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60" "-Xmx96m -XX:WasmJITCallThreshold=20" "-XX:-UseWasmJIT")
for i in $(seq "$k" "$n" 47); do
  opts=${sets[$((i % 12))]} seed=$((i + ${STORM_SEED:-0})) change=no; [ $((i / 12)) = 3 ] && change=yes
  root=$(mktemp -d "${TMPDIR:-/tmp}/storm.XXXXXX") || exit 2; mkdir -p "$root"/{app,work,tmp,home}
  "$DESKTOP_JAVA/bin/javac" --release 27 -d "$root/app" "$here/storm/Storm.java" || exit 2
  young=-Xmn6m; [[ $opts == *-Xmn* || $opts == *G1* ]] && young=
  # shellcheck disable=SC2086
  "$here/../launch.sh" "$root" $((seconds * 4 + 300)) $young -XX:ErrorFile=/tmp/hs_err.log "-Dstorm.options=$opts" $opts -cp @APP@ Storm "$threads" "$seconds" "$seed" $change > "$out/$i.out" 2> "$out/$i.err"
  code=$?; did=$(grep -a 'storm did' "$out/$i.err" | tail -1)
  if [ $code = 0 ] && [ "$(tail -1 "$out/$i.out")" = "wrong 0" ] && ! grep -aqE "WRONG|exit |code the program made was refused" "$out/$i.out" "$out/$i.err" && [ -n "$did" ]; then
    echo "storm $i ok [$opts] seed $seed change $change: $did"; rm -f "$out/$i".*
  else
    cp "$root"/tmp/hs_err* "$out/$i.hs_err.log" 2> /dev/null; echo "storm $i BAD exit $code [$opts] seed $seed change $change: $(grep -aE 'WRONG|exit |SIG|refused|Error' "$out/$i.out" "$out/$i.err" -h | head -3 | cut -c1-200 | tr '\n' '|') $did"
  fi
  rm -rf "$root"
done
