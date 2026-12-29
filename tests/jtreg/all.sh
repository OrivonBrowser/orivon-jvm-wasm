#!/usr/bin/env bash
# all.sh <suite> <k> <n>: OpenJDK's own tests under the real jtreg, on our Java: the tests of <suite> number k, k+n, k+2n... (k from 0).
# all.sh <suite> list: names them. all.sh <suite> only <file>: those named in the file.
#
# One line for each test (whole/results.py says which words) in $OUT/<suite>-<k>-<n>.tsv, and the counts last on standard output. Exit 0 once
# all have an answer, whatever it is. A test ours does not pass runs on desktop Java too, then on ours with nothing compiled, and one that ran out of time runs again, two at a time (NO_RETRY=1: not).
# $OUT/<suite>-<k>-<n>.failed.tar.zst keeps the .jtr of what failed.
#
# Needs root (whole/setup.sh mounts) and the variables whole/setup.sh names; the first run readies $JTREG_ROOT, which then stays.
#   JOBS (3)   TIMEOUT (10): times jtreg's own limits, in the end; TIMEOUT_FIRST (3) the first time    OUT ($JTREG_ROOT/out)   JTREG_JAVA_OPTIONS: options for our virtual machine
#   ONE_OF=1: of a file that holds the same test with several sets of flags, the first alone, before the shards are cut; and of the
#   sets of flags the IR framework tries, the first
#   RESUME=1: goes on where an ended run of the same share stopped    LONG=1: also the tests of whole/left-out-long.txt   JTREG_ARGS: more for jtreg   LAUNCH_TAB=1: each start of ours is a program in a tab of Orivon ($ORIVON; ../tab/README.md), the names then begin with tab-
#
# Suites: <root>/<path or :group>, <root> being hotspot/jtreg, jdk, jaxp, lib-test or langtools, as `jdk/:tier1`, `hotspot/jtreg/compiler/c2`.
# With `hot:` before it every method and loop is compiled the first time it runs.
# In compiler/ the tests that ask for HotSpot's compilers or a debug build run too; flags our Java does not have are ignored everywhere.
set -u
here=$(cd "$(dirname "$0")" && pwd); suite=${1:?suite} k=${2:?k, list or only} n=${3:-1}
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS
: "${JTREG_ROOT:=$HOME/orivon-jtreg}"; export JTREG_ROOT
if [ ! -e "$JTREG_ROOT/ready" ] || ! mountpoint -q /jt/jdk; then bash "$here/whole/setup.sh" >&2 || exit 2; touch "$JTREG_ROOT/ready"; fi
# Never while another run starts Java by it, unless it changed.
cmp -s "$here/whole/java.sh" "$JTREG_ROOT/outer/bin/java" || { cp "$here/whole/java.sh" "$JTREG_ROOT/outer/bin/java.new"; mv "$JTREG_ROOT/outer/bin/java.new" "$JTREG_ROOT/outer/bin/java"; }
path=${suite#hot:}; case $path in hotspot/jtreg/*) root=hotspot/jtreg ;; *) root=${path%%/*} ;; esac
sel=${path#"$root/"}; tests=/jt/repo/test/$root; cd "$tests" || exit 2
name=$(echo "$suite" | tr '/:' '__')-$k; [ "$k" = only ] && name=$name-$(basename "$n") || name=$name-$n
[ "${LAUNCH_TAB:-}" = 1 ] && name=tab-$name
work=/jt/work/$name; OUT=${OUT:-$JTREG_ROOT/out}; mkdir -p "$OUT"; [ "${RESUME:-}" = 1 ] || rm -rf "$work"; mkdir -p "$work"
export JAVA_HOME=/jt/cjdk
# What @requires asks is found out by a Java that has jtreg's own environment, not the one -e gives the tests.
case $path in *compiler*) pretend=ORIVON_PRETEND=1 ;; *) pretend=ORIVON_PRETEND=0 ;; esac
jtreg () { env -i "$pretend" TEST_VM_FLAGLESS=true PATH=/usr/bin:/bin HOME="$HOME" LANG=C.UTF-8 JAVA_HOME=/jt/cjdk /jt/cjdk/bin/java -jar /jt/jtreg/lib/jtreg.jar "$@"; }
common=(-automatic -ignore:quiet -othervm "-exclude:$tests/ProblemList.txt" "-exclude:$here/whole/left-out.txt" '-k:!headful&!printer&!sound&!external-dep' -compilejdk:/jt/cjdk -v:summary -retain:none)
[ -f "$tests/ProblemList.txt" ] || unset 'common[3]'
[ -f "$here/whole/left-out-$(echo "$root" | tr / -).txt" ] && common+=("-exclude:$here/whole/left-out-$(echo "$root" | tr / -).txt")
# Those that take desktop Java minutes: LONG=1 runs them too.
[ "${LONG:-}" = 1 ] || common+=("-exclude:$here/whole/left-out-long.txt")
if [ "$k" = only ]; then cp "$n" "$work/asked"
else
  jtreg -l -testjdk:/jt/cjdk -w "$work/list-w" -r "$work/list-r" "$sel" 2> "$work/list.err" | grep -E '^[^ ]+\.(java|sh|html|jasm)(#[^ ]+)?$' | sort > "$work/all"
  [ -s "$work/all" ] || { echo "no test in $suite: $(tail -2 "$work/list.err")" >&2; exit 2; }
  [ "$k" = list ] && { cat "$work/all"; exit 0; }
  [ "${ONE_OF:-}" = 1 ] && { sort -t'#' -k1,1 -us "$work/all" > "$work/one"; mv "$work/one" "$work/all"; }
  awk -v k="$k" -v n="$n" '(NR - 1) % n == k' "$work/all" > "$work/asked"
fi
ours=(-testjdk:/jt/jdk -vmoption:-XX:+IgnoreUnrecognizedVMOptions -e:TEST_VM_FLAGLESS=true)
theirs=(-testjdk:/jt/cjdk)
# Desktop Java has compilers but is no debug build: it too is to pass over a flag it does not know.
case $path in *compiler*) theirs+=(-vmoption:-XX:+IgnoreUnrecognizedVMOptions) ;; esac
# The program that loads libraries, with those of the tests (whole/natives.sh).
case $(. /jt/conf; echo "$JAVA_WASM") in *-pic.wasm) [ -d /jt/native ] && ours+=(-nativepath:/jt/native) theirs+=(-nativepath:/jt/native-desktop) ;; esac
case $path in *compiler*) ours+=(-e:ORIVON_PRETEND=1) ;; esac
case $suite in hot:*) ours+=(-vmoption:-XX:WasmJITCallThreshold=1 -vmoption:-XX:WasmJITLoopThreshold=1) ;; esac
[ "${LAUNCH_TAB:-}" = 1 ] && ours+=(-e:JTREG_TAB=1)
# The framework of the tests of C2 runs a program anew for each set of C2's flags, which are all one to ours.
[ "${ONE_OF:-}" = 1 ] && ours+=(-vmoption:-DScenarios=0)
for o in ${JTREG_JAVA_OPTIONS:-}; do ours+=("-vmoption:$o"); done
run () { local w=$1 j=$2 list=$3; shift 3; [ -s "$list" ] || return 0; jtreg "${common[@]}" "$@" -concurrency:"$j" -w "$w" -r "$w-report" ${JTREG_ARGS:-} $(< "$list") > "$w.log" 2>&1; rm -rf "$w/scratch"/* "$w/classes" "$w-report"; }
of () { python3 -I "$here/whole/results.py" "$suite" "$@"; }
T=${TIMEOUT:-10} first=${TIMEOUT_FIRST:-3}
cp "$work/asked" "$work/first"; [ "${RESUME:-}" != 1 ] || of "$work/w" "$work/asked" | awk -F'\t' '/\tnot selected: / {print $2}' > "$work/first"
run "$work/w" "${JOBS:-3}" "$work/first" "${ours[@]}" -timeoutFactor:"$first"
of "$work/w" "$work/asked" | awk -F'\t' '$3 == "timeout" {print $2}' > "$work/late"
if [ -s "$work/late" ] && [ -z "${NO_RETRY:-}" ]; then
  run "$work/late-w" 2 "$work/late" "${ours[@]}" -timeoutFactor:"$T"; cp -r "$work/late-w/." "$work/w/"
fi
of "$work/w" "$work/asked" | awk -F'\t' '$3 ~ /^(fail|error|timeout)$/ {print $2}' > "$work/bad"
run "$work/d" "${JOBS:-3}" "$work/bad" "${theirs[@]}" -timeoutFactor:4
# What only ours does not pass runs there once more with nothing compiled: the last word of its line says whose fault it is, the compiler's or not.
of "$work/w" "$work/bad" "$work/d" | awk -F'\t' '$3 ~ /^(fail|error)$/ {print $2}' > "$work/red"
run "$work/i" "${JOBS:-3}" "$work/red" "${ours[@]}" -vmoption:-XX:-UseWasmJIT -timeoutFactor:"$T"
of "$work/w" "$work/asked" "$work/d" "$work/i" > "$OUT/$name.tsv"
awk -F'\t' '$3 ~ /^(fail|error|timeout)$/ {print $2}' "$OUT/$name.tsv" | sed -E 's/\.[a-z]+#(.*)$/_\1.jtr/; s/\.(java|sh|html|jasm)$/.jtr/' > "$work/keep"
( cd "$work/w" && tar --ignore-failed-read -I zstd -cf "$OUT/$name.failed.tar.zst" -T "$work/keep" 2> /dev/null )
rm -rf "$work/d" "$work/i" "$work/late-w" "$work/list-w" "$work/list-r"; find "$JTREG_ROOT/tmp" -mindepth 1 -maxdepth 1 -mmin +60 -exec rm -rf {} + 2> /dev/null
echo "$name: $(cut -f3 "$OUT/$name.tsv" | sort | uniq -c | awk '{c=$1; $1=""; printf "%s%s %d", (NR > 1 ? "," : ""), $0, c}') of $(wc -l < "$work/asked")"
