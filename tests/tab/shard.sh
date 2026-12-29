#!/usr/bin/env bash
# shard.sh <what> <k> <n>: the k-th of n shares (from 1) of a set of programs, in a tab of Orivon; a line for each result, exit 0 whatever
# they are, so that a machine that runs many shares goes on. Where the tests' scripts look for things is as they say.
#   run:lang,net,files/Big     programs of tests/run.sh (run:all: every area)
#   jni                        those that load libraries, with java-pic.wasm (the compiler kit, on Linux)
#   jtreg | jtreg:<part>,...   OpenJDK's tests of tests/jtreg/list.txt, or those whose path holds a part
#   fuzz:<from>-<to>           random programs by their number, in all sets of options (FUZZ_CONFIGS: only these)
#   again:<options>:<from>-<to>:<minutes>   one batch of random programs again and again, in Node; tabagain:... in a tab (../fuzz/again.sh)
#   narrow                     a rare fault of some random programs under one change of the options at a time, in Node (../fuzz/narrow.sh)
#   ask                        what a processor that orders memory weakly makes of it: the rows of ../order/ASK, in Node
#   bench                      tests/bench/run.js, whole in share 1, with Node beside the tab
#   replay:<folder>            what LAUNCH_SAVE=<folder> kept of any of these (replay.mjs)
#   jtall:<suite>              all of a suite of OpenJDK's tests under jtreg itself (../jtreg/all.sh names them; Linux, by sudo where not root)
#   jcstress[:<mode>,...]      OpenJDK's test of the memory model (../stress/jcstress.sh)
#   tck[:<mode>,...]           that of java.util.concurrent, whole, in share 1 (../stress/tck.sh)
#   script:<path>              a script of tests/ that takes <k> <n> and starts Java by launch.sh or java.sh
# Several, with a space between, one after another. OUT (/tmp/tab-shard) takes what the programs left and the logs.
# KEEP=<folder>: in Node instead, keeping there what each start was given and answered, for replay:<folder> on a machine without these scripts.
set -u
T=$(cd "$(dirname "$0")/.." && pwd); what=${1:?see its head} k=${2:-1} n=${3:-1}
OUT=${OUT:-${TMPDIR:-/tmp}/tab-shard}; mkdir -p "$OUT" && OUT=$(cd "$OUT" && pwd)
: "${ORIVON:?ORIVON: the browser, built}" "${JAVA_WASM:?JAVA_WASM: java.wasm}" "${JAVA_HOME_IMAGE:?JAVA_HOME_IMAGE: the jdk folder beside it}"
export LAUNCH_TAB=1 LAUNCH_SAVE=${KEEP:-}; [ -n "$LAUNCH_SAVE" ] && { export LAUNCH_TAB=''; mkdir -p "$LAUNCH_SAVE"; LAUNCH_SAVE=$(cd "$LAUNCH_SAVE" && pwd); }
export SHARD=$k/$n TAB_LOG=${TAB_LOG:-$OUT/runs.log} JSPAWNHELPER=${JSPAWNHELPER:-$(dirname "$JAVA_WASM")/jspawnhelper.wasm} SHIM=${SHIM:-$ORIVON/node_modules/orivon-shim}
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS
image () { # the folder that is `/` for java.sh, at $JAVA_ROOT
  local h=$OUT/root/usr/lib/jvm/orivon
  export JAVA_ROOT=$OUT/root
  [ -e "$h/bin/java" ] && return
  mkdir -p "$h/bin"; cp -R "$JAVA_HOME_IMAGE/." "$h/"; cp "$JAVA_WASM" "$h/bin/java"; cp "$JSPAWNHELPER" "$h/lib/jspawnhelper"
}
for one in $what; do
  began=$SECONDS; echo "== $one, share $k of $n"
  case $one in
    run:*) mapfile -t names < <(tr , '\n' <<< "${one#run:}"); TMPDIR=$OUT bash "$T/run.sh" -v --keep "${names[@]}" ;;
    jni) [ "$(uname -sm)" = 'Linux x86_64' ] || { echo "not run: the compiler of these libraries is for Linux on x86-64; replay: runs what KEEP kept there"; continue; }
      JAVA_WASM=$(dirname "$JAVA_WASM")/java-pic.wasm TMPDIR=$OUT bash "$T/run.sh" -v --keep jni ;;
    jtreg) python3 "$T/jtreg/run.py" --out "$OUT/jtreg" ;;
    jtreg:*) mapfile -t names < <(tr , '\n' <<< "${one#jtreg:}"); python3 "$T/jtreg/run.py" --out "$OUT/jtreg" "${names[@]}" ;;
    fuzz:*)
      image; range=${one#fuzz:} from=${range%-*} to=${range#*-}
      all=$((to - from + 1)); first=$((from + all * (k - 1) / n)); last=$((from + all * k / n - 1))
      [ $first -gt $last ] || JAVA_ROOT=$OUT/root FUZZ_BUILD=$OUT/root/fuzz FUZZ_JOBS=${JOBS:-3} FUZZ_TIMEOUT=${FUZZ_TIMEOUT:-900} FUZZ_CMD="bash $T/java.sh" bash "$T/fuzz/fuzz.sh" "$first-$last" ;;
    again:* | tabagain:*)
      image; IFS=: read -r how options range minutes <<< "$one"; tab=1; [ "$how" = again ] && tab=''
      LAUNCH_TAB=$tab JAVA_ROOT=$OUT/root FUZZ_BUILD=$OUT/root/again FUZZ_CMD="bash $T/java.sh" AGAIN_OUT=$OUT/again JOBS=${JOBS:-3} bash "$T/fuzz/again.sh" "$options" "$range" "$minutes" ;;
    narrow)
      image; LAUNCH_TAB='' JAVA_ROOT=$OUT/root FUZZ_BUILD=$OUT/root/narrow FUZZ_CMD="bash $T/java.sh" JOBS=${JOBS:-3} bash "$T/fuzz/narrow.sh" $((k - 1)) "$n" ;;
    ask)
      image; LAUNCH_TAB='' JAVA_ROOT=$OUT/root FUZZ_BUILD=$OUT/root/ask FUZZ_CMD="bash $T/java.sh" JOBS=${JOBS:-2} bash "$T/order/ask.sh" "$k" "$n" ;;
    bench)
      [ "$k" = 1 ] || continue
      image; printf '#!/usr/bin/env bash\nLAUNCH_TAB= exec bash "%s/java.sh" "$@"\n' "$T" > "$OUT/node.sh"
      TAB_MAX=1 BENCH_CLASSES=$OUT/root/bench node "$T/bench/run.js" --engine "tab=bash $T/java.sh" --engine "node=bash $OUT/node.sh" --json "$OUT/bench.json" ;;
    jtall:*)
      as=(); [ "$(id -u)" = 0 ] || as=(sudo env "PATH=$PATH" "HOME=$HOME" "TAB_USER=${TAB_USER:-$(id -un)}")
      vars=(); for v in ORIVON SHIM DESKTOP_JAVA JAVA_WASM JAVA_HOME_IMAGE JSPAWNHELPER LAUNCH_TAB TAB_SANDBOX ONE_OF NO_RETRY JTREG_BUILD_JDK JAVA_HOME_21_X64 JOBS TIMEOUT TIMEOUT_FIRST; do [ -n "${!v:-}" ] && vars+=("$v=${!v}"); done
      ${as[@]+"${as[@]}"} env "${vars[@]}" JTREG_ROOT="$OUT/jtall" OUT="$OUT/jtall-out" bash "$T/jtreg/all.sh" "${one#jtall:}" $((k - 1)) "$n"
      [ "$(id -u)" = 0 ] || sudo chown -R "$(id -un)" "$OUT/jtall-out"
      awk -F'\t' '$3 ~ /^(fail|error|timeout)$/' "$OUT"/jtall-out/*.tsv | cut -c1-300 | sed 's/^/FAIL /' ;;
    jcstress | jcstress:*) modes=${one#jcstress}; modes=${modes#:}; JCS_OUT=$OUT/jcstress JCS_MODES=${modes//,/ } bash "$T/stress/jcstress.sh" $((k - 1)) "$n" ;;
    tck | tck:*) [ "$k" = 1 ] || continue; modes=${one#tck}; modes=${modes#:}; mapfile -t names < <(tr , '\n' <<< "$modes" | sed '/^$/d'); TCK_OUT=$OUT/tck bash "$T/stress/tck.sh" ${names[@]+"${names[@]}"} ;;
    replay:*) node "$T/tab/replay.mjs" "${one#replay:}" "$k" "$n" ;;
    script:*) bash "$T/${one#script:}" "$k" "$n" ;;
    *) echo "shard.sh: $one? See its head" >&2; exit 2 ;;
  esac
  echo "== $one, share $k of $n: status $?, $((SECONDS - began)) s"
done
[ -n "$LAUNCH_SAVE" ] && { echo "kept: $(ls "$LAUNCH_SAVE"/*.status 2> /dev/null | wc -l) starts"; exit 0; }
node "$T/tab/client.mjs" --count 2> /dev/null | tr -d '\n '; echo
state=$(node "$T/tab/client.mjs" --state)
node "$T/tab/client.mjs" --stop
mkdir -p "$OUT/browser"; for f in serve.log runs.jsonl; do [ -f "$state/$f" ] && cp "$state/$f" "$OUT/browser/"; done
exit 0
