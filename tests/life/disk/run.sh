#!/usr/bin/env bash
# run.sh [<out folder>]: files by the 100,000, a file past 4 GiB and an end beside a write, each on desktop Java, on ours in Node and in a tab (LAUNCH_TAB, with what
# tests/tab/README.md says). Needs what tests/run.sh needs. Each case is held to desktop's standard output and status. TIMEOUT: seconds for one start (1800).
# ONLY: a pattern of the names. DIRS, PER: the files (100 and 1000). MIB: the large file (4608). WHERE: of desktop node tab, which to run.
set -u
H=$(cd "$(dirname "$0")" && pwd); T=$(cd "$H/../.." && pwd); O=${1:-/tmp/life-disk}; mkdir -p "$O/classes"
"$DESKTOP_JAVA/bin/javac" --release 17 -d "$O/classes" "$H"/*.java || exit 2
bad=0
one () { # one <name> <where> <arguments>...
  local name=$1 where=$2; shift 2; local at=$O/$where/${ROOT:-$name}
  [[ $name =~ ${ONLY:-.} ]] || return 0
  [ -n "${ROOT:-}" ] || rm -rf "$at"; mkdir -p "$at"/{app,work,tmp,home}; cp "$O"/classes/*.class "$at/app/"
  local began=$SECONDS status
  case $where in
    desktop) LAUNCH_JAVA="$DESKTOP_JAVA/bin/java -XX:+UseSerialGC -Xmx512m" bash "$T/launch.sh" "$at" "${TIMEOUT:-1800}" -cp @APP@ "$@" > "$O/$where/$name.out" 2> "$O/$where/$name.err" ;;
    node) LAUNCH_TAB= bash "$T/launch.sh" "$at" "${TIMEOUT:-1800}" -cp @APP@ "$@" > "$O/$where/$name.out" 2> "$O/$where/$name.err" ;;
    tab) LAUNCH_TAB=1 bash "$T/launch.sh" "$at" "${TIMEOUT:-1800}" -cp @APP@ "$@" > "$O/$where/$name.out" 2> "$O/$where/$name.err" ;;
  esac
  status=$?; echo "$status" > "$O/$where/$name.status"
  local verdict=ok; [ "$where" = desktop ] || { cmp -s "$O/desktop/$name.out" "$O/$where/$name.out" && cmp -s "$O/desktop/$name.status" "$O/$where/$name.status"; } || { verdict=DIFFERS; bad=1; }
  echo "$name $where status $status $((SECONDS - began)) s $verdict :: $(grep -a ' ms$' "$O/$where/$name.err" | tr '\n' ' ')"
}
for where in ${WHERE:-desktop node tab}; do
  one files "$where" Files100k "${DIRS:-100}" "${PER:-1000}"
  one huge "$where" Huge "${MIB:-4608}"
  for how in halt exit; do ROOT=$how; rm -rf "$O/$where/$how"; one "$how-write" "$where" Halt write "$how"; one "$how-check" "$where" Halt check; ROOT=; done
done
exit $bad
