#!/usr/bin/env bash
# tck.sh [<mode>...]: the whole of OpenJDK's tck of java.util.concurrent (JSR166TestCase, some 5,000 methods) on our Java, one line a mode and
# each failure; exit 0 whatever was found. Logs in $TCK_OUT (default: beside the build). The modes (default: all, in this order):
#   late   as a site runs it              eager  everything compiled at its first call
#   off    -XX:-UseWasmJIT                inside late, with the tests of implementation details and ForkJoinPool's common pool of 1
# The variables are those of ../run.sh; TCK_JAVA is a command to try in place of ours; TCK_FILTER a regular expression for `<method>(<class>)`; without it
# all run but the two that start 65,536 virtual threads, more than the 512 this Java has.
set -u
here=$(cd "$(dirname "$0")" && pwd)
: "${DESKTOP_JAVA:?DESKTOP_JAVA: a desktop JDK 27}"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
B=${TCK_BUILD:-$HOME/.cache/orivon-tck}; mkdir -p "$B/classes"; out=${TCK_OUT:-$B/out}; mkdir -p "$out"
sum=8e495b634469d64fb8acfa3495a065cbacc8a0fff55ce1e31007be4c16dc57d3
sha () { if command -v sha256sum > /dev/null; then sha256sum "$1"; else shasum -a 256 "$1"; fi | cut -c1-64; }
if [ ! -f "$B/built" ]; then
  curl -sSfL --retry 4 -o "$B/junit.jar" "${MAVEN:-https://maven-central.storage-download.googleapis.com/maven2}/junit/junit/4.13.2/junit-4.13.2.jar" || exit 2
  [ "$(sha "$B/junit.jar")" = $sum ] || { echo "junit does not have its hash" >&2; exit 2; }
  src=$(python3 -c 'import sys; sys.path.insert(0, sys.argv[1]); import run; print(run.sources())' "$here/../jtreg") || exit 2
  "$DESKTOP_JAVA/bin/javac" -nowarn -proc:none --add-exports java.base/jdk.internal.util=ALL-UNNAMED -cp "$B/junit.jar" -d "$B/classes" "$src"/jdk/java/util/concurrent/tck/*.java "$here/tck/Tck.java" > "$B/javac.log" 2>&1 || { tail "$B/javac.log" >&2; exit 2; }
  touch "$B/built"
fi
[ -n "${TCK_JAVA:-}" ] && export LAUNCH_JAVA=$TCK_JAVA
[ $# -gt 0 ] || set -- late eager off inside
for mode; do
  root=$(mktemp -d "${TMPDIR:-/tmp}/tck.XXXXXX") || exit 2
  mkdir -p "$root/app" "$root/work" "$root/tmp" "$root/home"; cp -r "$B/classes" "$B/junit.jar" "$root/app/"
  vm=()
  case $mode in
    late) ;; eager) vm=(-XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1) ;; off) vm=(-XX:-UseWasmJIT) ;;
    inside) vm=(--add-opens java.base/java.util.concurrent=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED -Djsr166.testImplementationDetails=true
                -Djava.util.concurrent.ForkJoinPool.common.parallelism=1) ;;
    *) echo "no mode $mode" >&2; exit 2 ;; esac
  "$here/../launch.sh" "$root" "${TCK_SECONDS:-2400}" "${vm[@]}" --add-exports java.base/jdk.internal.util=ALL-UNNAMED "-Djsr166.delay.factor=${TCK_DELAY:-4}" \
    -cp @APP@/classes:@APP@/junit.jar Tck "${TCK_FILTER:-(?!test66k).*}" > "$out/$mode.log" 2>&1
  code=$?; cp "$root"/work/hs_err* "$out/" 2> /dev/null; rm -rf "$root"
  grep -aE '^(ERROR|FAILURE) ' "$out/$mode.log" | sed "s/^/$mode: /" | cut -c1-300
  [ $code -le 1 ] || echo "$mode: exit $code in $(grep -a '^start ' "$out/$mode.log" | tail -1 | cut -c7-)"
  echo "tck $mode: exit $code, $(grep -a '^ran ' "$out/$mode.log")"
done
