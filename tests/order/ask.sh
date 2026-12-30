#!/usr/bin/env bash
# ask.sh <job> <of>: the rows of ASK whose number gives <job> when they are dealt out to <of> jobs (4 is what ASK is made for). One line for each row:
#   ASK <job> | <what> | <options> <flags of Node> | <runs>, <bad> bad | <the first answers that were wrong>
# Needs what fuzz/again.sh does: JAVA_ROOT (holds usr/lib/jvm/orivon), SHIM, FUZZ_BUILD below JAVA_ROOT, FUZZ_CMD (tests/java.sh), DESKTOP_JAVA.
# JOBS (2) runs side by side, of 4 threads each. ASK_ONLY=<words>: the rows that hold them. ASK_SCALE multiplies the minutes by so many hundredths. Exit 0.
set -u
here=$(cd "$(dirname "$0")" && pwd); job=${1:?the job} of=${2:?of how many}; : "${JAVA_ROOT:?}" "${SHIM:?}" "${FUZZ_CMD:?}" "${FUZZ_BUILD:?}" "${DESKTOP_JAVA:?}"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
out=$FUZZ_BUILD/ask; mkdir -p "$out/classes"; out=$(cd "$out" && pwd)
"$DESKTOP_JAVA/bin/javac" --release 27 -nowarn -d "$out/classes" "$here"/*.java || { echo "ASK $job | javac failed"; exit 0; }
for flags in "" --liftoff-only --no-liftoff; do
  echo "ASK $job | processor $(uname -m) | $flags | $(NODE_FLAGS=$flags $FUZZ_CMD -Xlog:os=info -version 2>&1 | grep -ao 'Memory: 0/0.*' | head -1)"
done
one () { # one <row> <taker> <seconds> <program and arguments>
  local n=0 end=$((SECONDS + $3)) f vm; vm=$(sed -n 's|^// *vm: *||p' "$here/${4%% *}.java")
  while [ $SECONDS -lt $end ]; do n=$((n + 1)); f=$out/$1-$2-$n
    # shellcheck disable=SC2086
    timeout 300 $FUZZ_CMD -XX:+UseSerialGC -XX:+UnlockDiagnosticVMOptions $vm $options "-XX:ErrorFile=$f.hs" -cp "$out/classes" $4 > "$f.out" 2> "$f.err" < /dev/null; local status=$?
    if [ $status = 0 ] && cmp -s "$f.out" "$here/${4%% *}.expected"; then rm -f "$f".*; echo good
    else echo "bad exit $status: $( (tail -3 "$f.out"; grep -vaE '^\s*$|^#\s*$' "$f.err" | head -3) | cut -c1-160 | tr '\n' ' ')"; fi
  done
}
row=0
while IFS='|' read -r at minutes what options flags _; do
  case $at in '#'* | '') continue ;; esac
  row=$((row + 1)); at=$((at)); what=$(xargs <<< "$what"); options=$(xargs <<< "$options"); flags=$(xargs <<< "$flags")
  [ $(((at - 1) % of + 1)) = "$job" ] || continue
  [[ "$what $options $flags" == *"${ASK_ONLY:-}"* ]] || continue
  export NODE_FLAGS=$flags; seconds=$((minutes * 60 * ${ASK_SCALE:-100} / 100))
  case $what in
    order/*) for t in $(seq "${JOBS:-2}"); do one $row "$t" $seconds "${what#order/}" & done > "$out/$row.log"; wait
      echo "ASK $job | $what | $options $flags | $(grep -c . "$out/$row.log") runs, $(grep -c ^bad "$out/$row.log") bad | $(grep ^bad "$out/$row.log" | head -3 | tr '\n' ';')" ;;
    fuzz/*) AGAIN_OUT=$out/$row AGAIN_OPTIONS="-XX:+UnlockDiagnosticVMOptions $options" bash "$here/../fuzz/again.sh" "${what#fuzz/}" 2241-2252 "$((seconds / 60 > 0 ? seconds / 60 : 1))" > "$out/$row.log" 2>&1
      echo "ASK $job | $what | $options $flags | $(awk '/^AGAIN taker/ {r += $4; b += $6} END {print r + 0 " runs, " b + 0 " bad"}' "$out/$row.log") | $(grep -aE '^AGAIN (died|differ)|^again.sh: no' "$out/$row.log" | cut -c1-400 | tr '\n' ';')" ;;
  esac
done < "$here/ASK"
exit 0
