#!/usr/bin/env bash
# Runs the programs of tests/<area>/ and holds what each prints to <name>.expected, which desktop Java of the same release printed.
#
#   tests/run.sh [--record] [--java "<command>"] [--internet] [--keep] [-v] <area | area/Name | all>...
#
# Without --java the program under test is ours on the WASIX host, told by:
#   JAVA_WASM        java.wasm
#   JAVA_HOME_IMAGE  the folder that becomes /usr/lib/jvm/orivon (holds lib/modules)
#   JSPAWNHELPER     jspawnhelper.wasm (default: beside JAVA_WASM)
#   SHIM             the host's checkout (orivon-shim)
# --java "<command>" runs that command in this machine's own file system in place of `java`. --record runs desktop Java
# ($DESKTOP_JAVA/bin/java) four times, the last one with -Xint and the serial collector, and writes <name>.expected only
# when all four agree. javac is always $DESKTOP_JAVA's. JOBS (3) programs run at once; TIMEOUT_SCALE multiplies every
# limit (1, and 6 for ours).
#
# A program is <Name>.java (class Name has main; names are unique within an area), or <Name>.run for one that is all jars.
# Comment lines in its head say what it needs:
#   // needs: network | multicast | internet    (internet is skipped without --internet)
#   // release: 21                              javac --release (17)
#   // vm: -Xmx128m                             options for the virtual machine
#   // args: a b c                              arguments of the program
#   // timeout: 60                              seconds on desktop Java (60)
#   // jars: a.jar b.jar                        from tests/jars/lib (tests/jars/fetch.sh)
#   // main: pkg.Class                          for a .run: the class of those jars to start
#   // jar: a.jar                               for a .run: started as `java -jar a.jar`
#   // stdin: file                              beside the program, given as standard input
#   // native: libfoo.so foo.c bar.cpp          a JNI library, its sources in <name>.native/: built for this machine for desktop
#                                             Java, by scripts/jni-lib.sh for ours. java.library.path holds it, -Dapp is the folder
#                                             that does, and app/linux/ keeps this machine's build. With <name>.native/build.sh
#                                             and no source named, that builds ours (a jar brings desktop Java's own)
# `all` leaves out what has a run of its own (fuzz/fuzz.sh, jtreg/run.py, site/build.mjs). jni needs java-pic.wasm as JAVA_WASM and
# the compiler kit on the PATH, once `orivon-setup` has run.
# What is compared is standard output, and a last line `[exit N]` when the status is not 0 (`[timeout]` when it ran out).
set -u
TESTS=$(cd "$(dirname "$0")" && pwd)
: "${DESKTOP_JAVA:?DESKTOP_JAVA: the folder of a desktop JDK 27}"
JOBS=${JOBS:-3}
record=0 internet=0 keep=0 verbose=0 java="" wanted=()
while [ $# -gt 0 ]; do case $1 in
  --record) record=1 ;; --java) java=${2:?--java needs a command}; shift ;; --internet) internet=1 ;; --keep) keep=1 ;; -v) verbose=1 ;;
  -*) echo "unknown option $1" >&2; exit 2 ;; *) wanted+=("${1%/}") ;;
esac; shift; done
areas () { for d in "$TESTS"/*/; do d=$(basename "$d"); compgen -G "$TESTS/$d/*.java" > /dev/null || compgen -G "$TESTS/$d/*.run" > /dev/null || continue; case $d in fuzz|jtreg|site) ;; *) echo "$d" ;; esac; done; }
[ ${#wanted[@]} -gt 0 ] || { echo "usage: run.sh [--record] [--java <command>] <area|area/Name|all>..." >&2; exit 2; }
[ "${wanted[0]}" = all ] && mapfile -t wanted < <(areas)

# A command given by a relative path still has to be found from a program's working folder.
if [ -n "$java" ]; then first=${java%% *}; [[ $first == */* && $first != /* ]] && java=$PWD/$java; fi
mode=ours
[ $record = 1 ] && mode=record
[ -n "$java" ] && { [ $record = 1 ] && { echo "--record always runs desktop Java" >&2; exit 2; }; mode=command; }
if [ $mode = ours ]; then
  : "${JAVA_WASM:?JAVA_WASM: java.wasm (or give --java)}"; : "${JAVA_HOME_IMAGE:?JAVA_HOME_IMAGE: the folder holding lib/modules}"; : "${SHIM:?SHIM: the host checkout}"
  JSPAWNHELPER=${JSPAWNHELPER:-$(dirname "$JAVA_WASM")/jspawnhelper.wasm}
  [ -f "$JAVA_WASM" ] && [ -f "$JAVA_HOME_IMAGE/lib/modules" ] || { echo "no $JAVA_WASM or $JAVA_HOME_IMAGE/lib/modules" >&2; exit 2; }
  TIMEOUT_SCALE=${TIMEOUT_SCALE:-6}
  export JAVA_WASM JAVA_HOME_IMAGE JSPAWNHELPER SHIM
fi
TIMEOUT_SCALE=${TIMEOUT_SCALE:-1}
OUT=$(mktemp -d "${TMPDIR:-/tmp}/java-tests.XXXXXX") || exit 2
trap '[ $keep = 1 ] && echo "kept: $OUT" || rm -rf "$OUT"' EXIT
export DESKTOP_JAVA

# head <file> <key>: the value of the directive in the file's head.
head_of () { sed -n "s|^// *$2: *||p" "$1" | head -1; }

# compile <area> <release>: one jar of the area's programs of that release, with whatever jars they name on the class path.
compile () {
  local area=$1 rel=$2 src=() cp="" f j d=$OUT/$1/r$2
  for f in "$TESTS/$area"/*.java; do
    [ -e "$f" ] || continue
    local r; r=$(head_of "$f" release); [ "${r:-17}" = "$rel" ] || continue
    src+=("$f"); for j in $(head_of "$f" jars); do cp+="$TESTS/jars/lib/$j:"; done
  done
  [ ${#src[@]} -gt 0 ] || return 0
  mkdir -p "$d/classes"
  env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS "$DESKTOP_JAVA/bin/javac" --release "$rel" -encoding UTF-8 -nowarn -proc:none -cp "${cp:-.}" -d "$d/classes" "${src[@]}" > "$d/javac.log" 2>&1 &&
    env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS "$DESKTOP_JAVA/bin/jar" --create --file "$OUT/$1/r$2.jar" -C "$d/classes" . >> "$d/javac.log" 2>&1
}

# natives <area>: the libraries of the area's `// native:` lines, this machine's in <OUT>/<area>/linux, ours in <OUT>/<area>/wasm.
natives () {
  local area=$1 f name lib srcs s cxx
  for f in "$TESTS/$area"/*.java; do
    [ -e "$f" ] || continue
    name=$(basename "$f" .java)
    while read -r lib srcs; do
      [ -n "$lib" ] || continue
      local paths=(); cxx=cc
      for s in $srcs; do paths+=("$TESTS/$area/$name.native/$s"); [[ $s = *.c ]] || cxx=c++; done
      mkdir -p "$OUT/$area/linux" "$OUT/$area/wasm"
      if [ -z "$srcs" ]; then
        [ $mode != ours ] || "$TESTS/$area/$name.native/build.sh" "$OUT/$area/wasm/$lib" > "$OUT/$area/$name.build.log" 2>&1 || { tail -20 "$OUT/$area/$name.build.log"; return 1; }
        continue
      fi
      $cxx -shared -fPIC -O2 -pthread -I"$DESKTOP_JAVA/include" -I"$DESKTOP_JAVA/include/linux" "${paths[@]}" -o "$OUT/$area/linux/$lib" || return 1
      [ $mode != ours ] || JNI_INCLUDE=$DESKTOP_JAVA/include "$TESTS/../scripts/jni-lib.sh" "$OUT/$area/wasm/$lib" "${paths[@]}" -pthread > /dev/null || return 1
    done < <(sed -n 's|^// *native: *||p' "$f")
  done
}

# once <area> <name> <folder> <desktop vm options...>: one run; leaves <folder>/out (what is compared) and <folder>/err.
once () {
  local area=$1 name=$2 dir=$3; shift 3
  local f=$TESTS/$area/$name.java; [ -f "$f" ] || f=$TESTS/$area/$name.run
  local rel vm args t main jar stdin jars=() j status
  rel=$(head_of "$f" release); rel=${rel:-17}; vm=$(head_of "$f" vm); args=$(head_of "$f" args); t=$(head_of "$f" timeout); t=$(( ${t:-60} * TIMEOUT_SCALE ))
  main=$(head_of "$f" main); main=${main:-$name}; jar=$(head_of "$f" jar); stdin=$(head_of "$f" stdin)
  [ -n "$stdin" ] && stdin=$TESTS/$area/$stdin; stdin=${stdin:-/dev/null}
  for j in $(head_of "$f" jars) $jar; do jars+=("$TESTS/jars/lib/$j"); done
  local root=$dir/root
  mkdir -p "$dir" "$root/app" "$root/work" "$root/tmp" "$root/home"
  local files=("${jars[@]}"); [ -f "$OUT/$area/r$rel.jar" ] && files+=("$OUT/$area/r$rel.jar")
  for j in "${files[@]}"; do cp "$j" "$root/app/"; done
  local nat=()
  if grep -q '^// *native:' "$f"; then
    mkdir -p "$root/app/linux"; cp "$OUT/$area"/linux/. "$root/app/linux/" -r
    if [ $mode = ours ]; then cp -r "$OUT/$area"/wasm/. "$root/app/"; else cp -r "$OUT/$area"/linux/. "$root/app/"; fi
    nat=(-Djava.library.path=@APP@ -Dapp=@APP@ --enable-native-access=ALL-UNNAMED)
  fi
  # Files a program reads are those of the folder <name>.files, found in its working folder.
  [ -d "$TESTS/$area/$name.files" ] && cp -r "$TESTS/$area/$name.files/." "$root/work/"
  local cp="" call=()
  for j in "${files[@]}"; do cp+="@APP@/$(basename "$j"):"; done; cp=${cp%:}
  if [ -n "$jar" ]; then call=(-jar "@APP@/$jar"); else call=(-cp "$cp" "$main"); fi
  local common=(-XX:-UsePerfData -Xlog:disable -Xlog:all=warning:stderr $vm)
  local cmd=""; [ $mode != ours ] && cmd=${java:-$DESKTOP_JAVA/bin/java}
  local members=""; head_of "$f" needs | grep -qw multicast && members=1
  LAUNCH_MEMBERS=$members LAUNCH_JAVA=$cmd "$TESTS/launch.sh" "$root" "$t" "$@" "${common[@]}" ${nat[@]+"${nat[@]}"} "${call[@]}" $args < "$stdin" > "$dir/out" 2> "$dir/err"
  status=$?
  if [ $status = 124 ] || [ $status = 137 ]; then echo "[timeout]" >> "$dir/out"; elif [ $status != 0 ]; then echo "[exit $status]" >> "$dir/out"; fi
}

# one <area> <name>: writes <OUT>/<area>/<name>.result: "ok", or "FAIL why".
one () {
  local area=$1 name=$2 d=$OUT/$1/$2 result n
  local expected=$TESTS/$1/$2.expected
  if [ $mode = record ]; then
    for n in 1 2 3; do once "$area" "$name" "$d/$n"; done
    once "$area" "$name" "$d/4" -Xint -XX:+UseSerialGC
    result=ok
    for n in 2 3 4; do cmp -s "$d/1/out" "$d/$n/out" || result="FAIL changes its answer (run $n)"; done
    grep -q '^\[timeout\]' "$d/1/out" && result="FAIL ran out of time"
    # A status other than 0 is a fault of the program unless its head says it is meant.
    local f=$TESTS/$area/$name.java; [ -f "$f" ] || f=$TESTS/$area/$name.run
    local want; want=$(head_of "$f" exit)
    [ "$result" = ok ] && [ "$(sed -n 's/^\[exit \([0-9]*\)\]$/\1/p' "$d/1/out" | tail -1)" != "$want" ] && result="FAIL status is not the one its head says"
    if [ "$result" = ok ]; then cp "$d/1/out" "$expected"; else rm -f "$expected"; fi
  else
    once "$area" "$name" "$d/1"
    if [ ! -f "$expected" ]; then result="FAIL no .expected (run --record)"
    elif cmp -s "$expected" "$d/1/out"; then result=ok
    else result="FAIL"; fi
    [ $mode = ours ] && rm -rf "$d/1/root"
  fi
  echo "$result" > "$OUT/$area/$name.result"
}

passed=0 failed=0
for w in "${wanted[@]}"; do
  area=${w%%/*}; only=""; [ "$area" != "$w" ] && only=${w#*/}
  [ -d "$TESTS/$area" ] || { echo "$area: no such area"; failed=$((failed + 1)); continue; }
  began=$SECONDS; mkdir -p "$OUT/$area"; names=(); skipped=0
  for f in "$TESTS/$area"/*.java "$TESTS/$area"/*.run; do
    [ -e "$f" ] || continue
    n=$(basename "$f"); n=${n%.*}
    [ -z "$only" ] || [ "$n" = "$only" ] || continue
    if [ $internet = 0 ] && head_of "$f" needs | grep -qw internet; then skipped=$((skipped + 1)); continue; fi
    for j in $(head_of "$f" jars) $(head_of "$f" jar); do [ -f "$TESTS/jars/lib/$j" ] || { bash "$TESTS/jars/fetch.sh" || { echo "$area: the jars could not be fetched"; exit 2; }; }; done
    names+=("$n")
  done
  [ ${#names[@]} -gt 0 ] || { echo "$area: no program ran"; failed=$((failed + 1)); continue; }
  broken=0
  for rel in $(for n in "${names[@]}"; do f=$TESTS/$area/$n.java; [ -f "$f" ] && { r=$(head_of "$f" release); echo "${r:-17}"; }; done | sort -u); do
    compile "$area" "$rel" || { echo "$area: javac --release $rel failed"; head -20 "$OUT/$area/r$rel/javac.log"; broken=1; }
  done
  natives "$area" || { echo "$area: the libraries did not build"; broken=1; }
  [ $broken = 1 ] && { failed=$((failed + ${#names[@]})); continue; }
  for n in "${names[@]}"; do
    while [ "$(jobs -rp | wc -l)" -ge "$JOBS" ]; do wait -n; done
    one "$area" "$n" &
  done
  wait
  ok=0; bad=()
  for n in "${names[@]}"; do
    r=$(cat "$OUT/$area/$n.result" 2> /dev/null || echo "FAIL the runner lost it")
    if [ "$r" = ok ]; then ok=$((ok + 1)); [ $verbose = 1 ] && echo "  ok   $area/$n"; continue; fi
    bad+=("$n"); echo "  $r: $area/$n"
    if [ $mode != record ] && [ -f "$TESTS/$area/$n.expected" ]; then
      diff "$TESTS/$area/$n.expected" "$OUT/$area/$n/1/out" | head -8 | sed 's/^/       /'
    fi
    head -12 "$OUT/$area/$n/1/err" 2> /dev/null | cut -c1-200 | sed 's/^/     ! /'
  done
  passed=$((passed + ok)); failed=$((failed + ${#bad[@]}))
  verb=passed; [ $mode = record ] && verb=recorded
  echo "$area: $ok/${#names[@]} $verb$([ $skipped = 0 ] || echo ", $skipped skipped")$([ ${#bad[@]} = 0 ] || echo ", FAILED: ${bad[*]}") ($((SECONDS - began))s)"
done
echo "total: $passed ok, $failed failed"
[ $failed = 0 ] && [ $passed -gt 0 ]
