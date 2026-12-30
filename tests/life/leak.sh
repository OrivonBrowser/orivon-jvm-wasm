#!/usr/bin/env bash
# leak.sh <life.jar> [loaders]: the memory of the process while class loaders are made and dropped, in Node: what the compiled code of classes that are gone holds. Red while it
# grows by more than 150 MB from a third of the run to its end. JAVA_ROOT and SHIM as tests/java.sh says.
set -u
H=$(cd "$(dirname "$0")/.." && pwd); jar=$1 count=${2:-9000}; cp "$jar" "$JAVA_ROOT/life.jar"; log=$(mktemp)
bash "$H/java.sh" -cp /life.jar Limits loaders "$count" 5 > "$log" 2>&1 & p=$!
rss () { awk '/VmRSS/{print int($2/1024)}' /proc/$p/status 2> /dev/null; }
third='' last=0
while kill -0 $p 2> /dev/null; do now=$(rss); [ -n "$now" ] && [ "$now" -gt 0 ] && last=$now; [ -z "$third" ] && grep -a -q "^~$((count / 10 * 3)) loaders" "$log" && third=$last; sleep 1; done
wait $p; rc=$?; grep -a -E '^(~fresh|wrong)' "$log"; echo "code $rc, ${third:-?} MB after a third, $last MB at the end"
[ $rc = 0 ] && [ -n "$third" ] && [ $((last - third)) -lt 150 ]
