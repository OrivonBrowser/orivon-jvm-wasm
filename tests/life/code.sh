#!/usr/bin/env bash
# code.sh [<out folder>]: compiled code in numbers (tests/jit/Slots, src/Limits), each case on desktop Java and then in WHERE (tab: LAUNCH_TAB with what tests/tab/README.md
# says; node). Standard output, but for lines that begin with "~", and status are held to desktop's. ONLY: a pattern of the names. TIMEOUT: seconds for one start (1800).
set -u
H=$(cd "$(dirname "$0")" && pwd); T=$H/..; O=${1:-/tmp/life-code}; mkdir -p "$O/classes"
"$DESKTOP_JAVA/bin/javac" -d "$O/classes" -sourcepath "$H/src:$T/bench/src" "$H/src/Life.java" "$H/src/Limits.java" "$T/jit/Slots.java" || exit 2
bad=0
while read -r name args; do
  [[ $name =~ ${ONLY:-.} ]] || continue
  for where in desktop ${WHERE:-tab}; do
    at=$O/$where/$name; rm -rf "$at"; mkdir -p "$at"/{app,work,tmp,home}; cp "$O"/classes/*.class "$at/app/"
    began=$SECONDS
    case $where in
      desktop) LAUNCH_JAVA="$DESKTOP_JAVA/bin/java -XX:+UseSerialGC -Xmx512m -Xss1m" bash "$T/launch.sh" "$at" "${TIMEOUT:-1800}" -cp @APP@ $args < /dev/null > "$at.out" 2> "$at.err" ;;
      node) LAUNCH_TAB= bash "$T/launch.sh" "$at" "${TIMEOUT:-1800}" -cp @APP@ $args < /dev/null > "$at.out" 2> "$at.err" ;;
      tab) LAUNCH_TAB=1 bash "$T/launch.sh" "$at" "${TIMEOUT:-1800}" -cp @APP@ $args < /dev/null > "$at.out" 2> "$at.err" ;;
    esac
    status=$?; verdict=ok
    { grep -av '^~' "$at.out"; echo "status $status"; } > "$at.held"
    [ "$where" = desktop ] || cmp -s "$O/desktop/$name.held" "$at.held" || { verdict=DIFFERS; bad=1; }
    echo "$name $where status $status $((SECONDS - began)) s $verdict :: $(tr '\n' ' ' < "$at.out" | cut -c1-900)"
    [ $verdict = ok ] || grep -av '^Picked' "$at.err" | tail -5
  done
done <<'CASES'
slots60k Slots 60000 x
slots200k Slots 200000 x
methods50k Limits methods 50000 100 300
methods200k Limits methods 200000 100 300
threads200x5000 Limits threadmethods 200 5000
storm8x5000 Limits storm 8 5000
storm64x500 Limits storm 64 500
bigmethod Limits bigmethod 4000
CASES
exit $bad
