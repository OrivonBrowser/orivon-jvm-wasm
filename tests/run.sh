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
#   // needs: quiet                             measures time: runs by itself, once the area's others have ended
#                                             -Dmachine.late=<microseconds> says how late this machine wakes a plain sleeper (Late.java)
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
# `all` leaves out what has a run of its own (bytecode/run.py, cpplink/run.sh, debugger/jdb.py, fuzz/fuzz.sh, gui/gui.mjs, jtreg/run.py,
# options/run.py, site/build.mjs, tab/many-starts.sh). Programs with a library of their own (jni, jnisig, ffm) need java-pic.wasm, beside JAVA_WASM or as
# it, and the compiler kit on the PATH, once `orivon-setup` has run.
# SHARD=<k>/<n> runs the k-th of n shares (from 1) of the programs named.
# A program that cannot run here (a `// native:` one of ours without the compiler kit on Linux x86-64, or on a JAVA_WASM that loads no
# library; one for --internet; one of another share) is told as not run and is no failure; a name that matches no program is one. The
# last lines count every program named: ran, and not run and why. Exit 0 needs no failure and at least one program that ran.
# What is compared is standard output, and a last line `[exit N]` when the status is not 0 (`[timeout]` when it ran out).
# <Name>.ours, beside <Name>.expected, is what ours prints in its place where notes/docs/java.mdx names the difference: taken whole from a run, never
# written. Such a program is told as "differs as known" and is no failure; with any other answer it is one.
set -u
TESTS=$(cd "$(dirname "$0")" && pwd)
: "${DESKTOP_JAVA:?DESKTOP_JAVA: the folder of a desktop JDK 27}"
JOBS=${JOBS:-3}
record=0 internet=0 keep=0 verbose=0 java="" wanted=()
while [ $# -gt 0 ]; do case $1 in
  --record) record=1 ;; --java) java=${2:?--java needs a command}; shift ;; --internet) internet=1 ;; --keep) keep=1 ;; -v) verbose=1 ;;
  -*) echo "unknown option $1" >&2; exit 2 ;; *) wanted+=("${1%/}") ;;
esac; shift; done
OWN="bytecode cpplink debugger fuzz gui jtreg options site tab"
areas () { for d in "$TESTS"/*/; do d=$(basename "$d"); compgen -G "$TESTS/$d/*.java" > /dev/null || compgen -G "$TESTS/$d/*.run" > /dev/null || continue; case " $OWN " in *" $d "*) ;; *) echo "$d" ;; esac; done; }
[ ${#wanted[@]} -gt 0 ] || { echo "usage: run.sh [--record] [--java <command>] <area|area/Name|all>..." >&2; exit 2; }
left_out=""
if [ "${wanted[0]}" = all ]; then
  mapfile -t wanted < <(areas)
  for d in $OWN; do [ -d "$TESTS/$d" ] && left_out+=" $d"; done
fi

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
  # What the host has to say, on standard error: `one` looks there for code that the engine refused.
  export JAVA_WASM JAVA_HOME_IMAGE JSPAWNHELPER SHIM ORIVON_WASIX_NOTES=1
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

# loads_libraries: the program for one with a library of its own: java-pic.wasm beside, where JAVA_WASM is the plain java.wasm.
loads_libraries () {
  local beside; beside=$(dirname "$JAVA_WASM")/java-pic.wasm
  if [ "$(basename "$JAVA_WASM")" = java.wasm ] && [ -f "$beside" ]; then echo "$beside"; else echo "$JAVA_WASM"; fi
}

# cannot <file>: why ours cannot run this program on this machine with this program file; nothing where it can.
cannot () {
  [ $mode = ours ] && grep -q '^// *native:' "$1" || return 0
  if [ "$(uname -sm)" != 'Linux x86_64' ] || ! command -v orivon-cc > /dev/null; then echo "libraries need the compiler kit, on Linux x86-64"
  # Only the program that loads no library holds these words.
  elif grep -aq 'loads no native library' "$(loads_libraries)"; then echo "libraries need java-pic.wasm, beside JAVA_WASM or as it"
  fi
}

# natives <area>: the libraries of the area's `// native:` lines, this machine's in <OUT>/<area>/linux, ours in <OUT>/<area>/wasm.
natives () {
  local area=$1 f name lib srcs s cxx
  for f in "$TESTS/$area"/*.java; do
    [ -e "$f" ] && [ -z "$(cannot "$f")" ] || continue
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
  [ -z "${LATE:-}" ] || common+=("-Dmachine.late=$LATE")
  local cmd=""; [ $mode != ours ] && cmd=${java:-$DESKTOP_JAVA/bin/java}
  local members=""; head_of "$f" needs | grep -qw multicast && members=1
  local program=${JAVA_WASM:-}; [ $mode = ours ] && [ ${#nat[@]} -gt 0 ] && program=$(loads_libraries)
  LAUNCH_MEMBERS=$members JAVA_WASM=$program LAUNCH_JAVA=$cmd "$TESTS/launch.sh" "$root" "$t" "$@" "${common[@]}" ${nat[@]+"${nat[@]}"} "${call[@]}" $args < "$stdin" > "$dir/out" 2> "$dir/err"
  status=$?
  if [ $status = 124 ] || [ $status = 137 ]; then echo "[timeout]" >> "$dir/out"; elif [ $status != 0 ]; then echo "[exit $status]" >> "$dir/out"; fi
}

# one <area> <name>: writes <OUT>/<area>/<name>.result: "ok", or "FAIL why".
one () {
  local area=$1 name=$2 d=$OUT/$1/$2 result n
  local expected=$TESTS/$1/$2.expected
  if [ $mode = record ]; then
    for n in 1 2 3; do once "$area" "$name" "$d/$n"; done
    once "$area" "$name" "$d/4" -Xint $(head_of "$TESTS/$area/$name.java" vm 2> /dev/null | grep -qE -- "-XX:\+Use\w*GC" || echo -XX:+UseSerialGC)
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
    # <Name>.ours: what ours is known to print in its place, whole, taken from a run; notes/docs/java.mdx says why. Any other answer is a failure.
    elif [ $mode = ours ] && cmp -s "$TESTS/$1/$2.ours" "$d/1/out"; then result=known
    else result="FAIL"; fi
    # Java goes on in the interpreter where the engine takes no module of the compiler's: right answers, and a fault all the same.
    [ $mode = ours ] && grep -sq 'code the program made was refused' "$d/1/err" "$d/1/tab.log" && result="FAIL the compiler made code that no engine takes"
    [ $mode = ours ] && rm -rf "$d/1/root"
  fi
  echo "$result" > "$OUT/$area/$name.result"
}

passed=0 failed=0 seen=0 differ=0 LATE=""
all=0 ran=0 others=0 offline=0 unfit=0 unbuilt=0
declare -A reasons=()
for w in "${wanted[@]}"; do
  area=${w%%/*}; only=""; [ "$area" != "$w" ] && only=${w#*/}
  [ -d "$TESTS/$area" ] || { echo "$area: no such area"; failed=$((failed + 1)); continue; }
  began=$SECONDS; mkdir -p "$OUT/$area"; names=(); skipped=0 found=0 elsewhere=0 why=""; held=()
  for f in "$TESTS/$area"/*.java "$TESTS/$area"/*.run; do
    [ -e "$f" ] || continue
    n=$(basename "$f"); n=${n%.*}
    [ -z "$only" ] || [ "$n" = "$only" ] || continue
    found=$((found + 1)); all=$((all + 1))
    seen=$((seen + 1)); [ -z "${SHARD:-}" ] || [ $((seen % ${SHARD#*/})) = $((${SHARD%/*} - 1)) ] || { elsewhere=$((elsewhere + 1)); continue; }
    if [ $internet = 0 ] && head_of "$f" needs | grep -qw internet; then skipped=$((skipped + 1)); continue; fi
    c=$(cannot "$f"); [ -z "$c" ] || { why=$c; held+=("$n"); continue; }
    names+=("$n")
  done
  others=$((others + elsewhere)); offline=$((offline + skipped)); unfit=$((unfit + ${#held[@]}))
  [ $found -gt 0 ] || { echo "$area: no program ${only:+named $only }to run"; failed=$((failed + 1)); continue; }
  [ ${#held[@]} = 0 ] || { echo "$area: not run here: $why (${held[*]})"; reasons[$why]=$((${reasons[$why]:-0} + ${#held[@]})); }
  if [ ${#names[@]} = 0 ]; then
    [ $skipped = 0 ] || echo "$area: not run here: $skipped need --internet"
    [ $elsewhere != $found ] || echo "$area: not run here: no program of share $SHARD"
    continue
  fi
  # compile and natives build every program of the area, not only this share's: the jars of them all have to be there.
  for f in "$TESTS/$area"/*.java "$TESTS/$area"/*.run; do
    [ -e "$f" ] || continue
    for j in $(head_of "$f" jars) $(head_of "$f" jar); do [ -f "$TESTS/jars/lib/$j" ] || { bash "$TESTS/jars/fetch.sh" || { echo "$area: the jars could not be fetched"; exit 2; }; }; done
  done
  broken=0
  for rel in $(for n in "${names[@]}"; do f=$TESTS/$area/$n.java; [ -f "$f" ] && { r=$(head_of "$f" release); echo "${r:-17}"; }; done | sort -u); do
    compile "$area" "$rel" || { echo "$area: javac --release $rel failed"; head -20 "$OUT/$area/r$rel/javac.log"; broken=1; }
  done
  natives "$area" || { echo "$area: the libraries did not build"; broken=1; }
  [ $broken = 1 ] && { failed=$((failed + ${#names[@]})); unbuilt=$((unbuilt + ${#names[@]})); continue; }
  ran=$((ran + ${#names[@]}))
  quiet=()
  for n in "${names[@]}"; do
    f=$TESTS/$area/$n.java; [ -f "$f" ] || f=$TESTS/$area/$n.run
    if head_of "$f" needs | grep -qw quiet; then quiet+=("$n"); continue; fi
    while [ "$(jobs -rp | wc -l)" -ge "$JOBS" ]; do wait -n; done
    one "$area" "$n" &
  done
  wait
  for n in ${quiet[@]+"${quiet[@]}"}; do
    LATE=$(env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVA_OPTIONS "$DESKTOP_JAVA/bin/java" "$TESTS/Late.java") || LATE=0
    [ "$LATE" -lt 5000 ] || echo "  this machine wakes a plain sleeper up to $((LATE / 1000)) ms late, which $area/$n is told"
    one "$area" "$n"; LATE=""
  done
  ok=0; bad=() known=()
  for n in "${names[@]}"; do
    r=$(cat "$OUT/$area/$n.result" 2> /dev/null || echo "FAIL the runner lost it")
    if [ "$r" = ok ]; then ok=$((ok + 1)); [ $verbose = 1 ] && echo "  ok   $area/$n"; continue; fi
    if [ "$r" = known ]; then known+=("$n"); echo "  differs as known: $area/$n"; continue; fi
    bad+=("$n"); echo "  $r: $area/$n"
    if [ $mode != record ] && [ -f "$TESTS/$area/$n.expected" ]; then
      diff "$TESTS/$area/$n.expected" "$OUT/$area/$n/1/out" | head -${DIFF_LINES:-8} | sed 's/^/       /'
    fi
    head -12 "$OUT/$area/$n/1/err" 2> /dev/null | cut -c1-200 | sed 's/^/     ! /'
  done
  passed=$((passed + ok)); failed=$((failed + ${#bad[@]})); differ=$((differ + ${#known[@]}))
  verb=passed; [ $mode = record ] && verb=recorded
  echo "$area: $ok/${#names[@]} $verb$([ $skipped = 0 ] || echo ", $skipped skipped")$([ ${#known[@]} = 0 ] || echo ", differ as known: ${known[*]}")$([ ${#bad[@]} = 0 ] || echo ", FAILED: ${bad[*]}") ($((SECONDS - began))s)"
done
echo "programs: $all, ran $ran, not run $((all - ran))"
[ $others = 0 ] || echo "  not run: $others of other shares"
[ $offline = 0 ] || echo "  not run: $offline need --internet"
for w in "${!reasons[@]}"; do echo "  not run: ${reasons[$w]}, as $w"; done
[ $unbuilt = 0 ] || echo "  not run: $unbuilt did not build (counted as failed)"
[ -z "$left_out" ] || echo "  not among them, having runs of their own:$left_out"
echo "total: $passed ok, $failed failed$([ $differ = 0 ] || echo ", $differ differ as known")"
[ $failed = 0 ] && [ $((passed + differ)) -gt 0 ]
