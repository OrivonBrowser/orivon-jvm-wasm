#!/usr/bin/env bash
# jcstress.sh <k> <n>: shard k (0 to n-1) of n of jcstress, OpenJDK's test of the memory model, against our Java. A line a test that is not
# plainly ok, then `shard k/n <mode>: <counts>`; exit 0 whatever was found. The whole answer is in $JCS_OUT/<mode>-<k>-<n>.log.
#
#   JCS_MODES   which of these, in order (compiled mixed0 mixed1 interpreted):
#                 compiled     the actors run as WebAssembly
#                 interpreted  -XX:-UseWasmJIT
#                 mixed0       the first, third... actor is interpreted, the others compiled; mixed1 the reverse (jcstress/Pad.java)
#   JCS_MS      milliseconds for each of a test's rounds (100): a test takes about 1 s with it
#   JCS_FILTER  a regular expression a test's whole name has to match (.*)
#   JCS_BUILD   where jcstress is fetched and built once, with Maven (~/.cache/orivon-jcstress)
#   JCS_JAVA    a command to be tried in place of ours, such as $DESKTOP_JAVA/bin/java (its mixed modes say nothing)
# Else DESKTOP_JAVA, JAVA_WASM, JAVA_HOME_IMAGE and SHIM, as ../run.sh says. ARM leaves fewer orders to chance than x86: run it on both.
set -u
here=$(cd "$(dirname "$0")" && pwd)
k=${1:?shard} n=${2:?of how many}
: "${DESKTOP_JAVA:?DESKTOP_JAVA: a desktop JDK 27}"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
commit=1d143cbd430f4cca63a8f0c8c1fad3aabc065421 sum=96bac76099c276431af40e2d9141def0b8bc8f395d18ae14232f0b2ac6f24bbe
B=${JCS_BUILD:-$HOME/.cache/orivon-jcstress}; mkdir -p "$B"; B=$(cd "$B" && pwd)
out=${JCS_OUT:-$B/out}; mkdir -p "$out"
sha () { if command -v sha256sum > /dev/null; then sha256sum "$1"; else shasum -a 256 "$1"; fi | cut -c1-64; }
if [ ! -f "$B/jcstress.jar" ]; then
  curl -sSfL --retry 4 -o "$B/src.tar.gz" "https://codeload.github.com/openjdk/jcstress/tar.gz/$commit" || exit 2
  [ "$(sha "$B/src.tar.gz")" = $sum ] || { echo "jcstress does not have its hash" >&2; exit 2; }
  rm -rf "$B/src"; mkdir "$B/src"; tar xzf "$B/src.tar.gz" -C "$B/src" --strip-components=1
  (cd "$B/src" && mvn -B -q -DskipTests -T 2 clean package -pl tests-all -am) > "$B/build.log" 2>&1 || { tail -20 "$B/build.log" >&2; exit 2; }
  mv "$B/src/tests-all/target/jcstress.jar" "$B/jcstress.jar"; rm -rf "$B/src"
fi
mark=$(find "$here/jcstress" -name '*.java' | sort | xargs cat | cksum | tr ' ' -)
if [ ! -f "$B/driver-$mark" ]; then
  rm -rf "$B"/driver*; mkdir "$B/driver"
  "$DESKTOP_JAVA/bin/javac" -proc:none -cp "$B/jcstress.jar" -d "$B/driver" $(find "$here/jcstress" -name '*.java') || exit 2
  for w in 0 1; do "$DESKTOP_JAVA/bin/java" -cp "$B/driver:$B/jcstress.jar" Pad "$B/jcstress.jar" "$B/pad$w.jar" $w || exit 2; done
  touch "$B/driver-$mark"
fi
root=$(mktemp -d "${TMPDIR:-/tmp}/jcstress.XXXXXX") || exit 2
trap 'rm -rf "$root"' EXIT
mkdir -p "$root/app" "$root/work" "$root/tmp" "$root/home"
for f in jcstress.jar pad0.jar pad1.jar; do ln "$B/$f" "$root/app/$f" 2> /dev/null || cp "$B/$f" "$root/app/$f"; done
cp -r "$B/driver" "$root/app/driver"
[ -n "${JCS_JAVA:-}" ] && export LAUNCH_JAVA=$JCS_JAVA
chunk=100 ms=${JCS_MS:-100}
for mode in ${JCS_MODES:-compiled mixed0 mixed1 interpreted}; do
  log=$out/$mode-$k-$n.log; : > "$log"; from=0 cp=@APP@/driver:@APP@/jcstress.jar jit=()
  case $mode in mixed0) cp=@APP@/pad0.jar:$cp ;; mixed1) cp=@APP@/pad1.jar:$cp ;; interpreted) if [ -n "${JCS_JAVA:-}" ]; then jit=(-Xint); else jit=(-XX:-UseWasmJIT); fi ;; compiled) ;; *) echo "no mode $mode" >&2; exit 2 ;; esac
  while :; do
    part=$root/part
    "$here/../launch.sh" "$root" $((chunk * (4 + ms / 25) + 120)) -XX:-RestrictContended -Xmx400m ${jit[@]+"${jit[@]}"} ${JCS_VM:-} -cp "$cp" Jcs "$k" "$n" $from $chunk "$ms" "${JCS_FILTER:-.*}" > "$part" 2>&1; code=$?
    grep -a -v '^start \|^end ' "$part" >> "$log"
    grep -aq '^end ' "$part" && { total=$(sed -n 's/^end //p' "$part"); from=$((from + chunk)); [ $from -ge "$total" ] && break; continue; }
    last=$(sed -n 's/^start //p' "$part" | tail -1)
    [ -n "$last" ] || { echo "nothing ran in mode $mode (exit $code): $(tail -3 "$part" | cut -c1-300)"; break; }
    # 77: the program itself gave up after a test, and has said why.
    [ $code = 77 ] || { case $code in 124 | 137) what=HANG ;; *) what=CRASH ;; esac; echo "$what $last | exit $code" >> "$log"; cp "$part" "$log.$what-${last%% *}"; }
    from=$((${last%% *} + 1))
  done
  # Desktop Java refuses some tests itself (jcstress/refused.txt, made by a run with JCS_JAVA): the same answer from ours is REFUSED, not MISMATCH.
  [ -n "${JCS_JAVA:-}" ] || { awk 'NR == FNR { no[$1]; next } $1 == "MISMATCH" && ($3 in no) { $1 = "REFUSED" } { print }' "$here/jcstress/refused.txt" "$log" > "$log.new" && mv "$log.new" "$log"; }
  grep -aE '^(FORBIDDEN|MISMATCH|ERROR|TIMEOUT|HANG|CRASH) ' "$log" | sed "s/^/$mode: /" | cut -c1-400
  counts=$(grep -aoE '^(ok|REFUSED|INTERESTING|FORBIDDEN|MISMATCH|ERROR|TIMEOUT|HANG|CRASH) ' "$log" | sort | uniq -c | awk '{printf "%s %s, ", $1, $2}')
  # The exit status says nothing: a mode that tested nothing has to be seen in the line itself.
  echo "shard $k/$n $mode: ${counts:-NOTHING COUNTED: 0 results, this mode tested NOTHING; see $log}"
done
