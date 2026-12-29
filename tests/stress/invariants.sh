#!/usr/bin/env bash
# invariants.sh <k> <n>: shard k (0 to n-1) of n of the cases of tests/threads/Invariants.java (locks, queues, pools), for long. A line a case, then
# `shard k/n: <counts>`; exit 0 whatever was found. INV_MS: milliseconds for each case and number of threads (60000); INV_THREADS ("2 8 64").
# INV_VM: more options for Java. The other variables are those of ../run.sh; LAUNCH_TAB=1 for a tab.
set -u
here=$(cd "$(dirname "$0")" && pwd) k=${1:?shard} n=${2:?of how many}
root=$(mktemp -d "${TMPDIR:-/tmp}/invariants.XXXXXX") || exit 2; trap 'rm -rf "$root"' EXIT
mkdir -p "$root"/{app,work,tmp,home}
"$DESKTOP_JAVA/bin/javac" --release 21 -nowarn -d "$root/app" "$here/../threads/Invariants.java" 2> /dev/null || { echo "Invariants does not compile"; exit 2; }
threads=(${INV_THREADS:-2 8 64}); i=0 right=0 wrong=0
while read -r name; do
  [ $((i++ % n)) = "$k" ] || continue
  out=$("$here/../launch.sh" "$root" $((${INV_MS:-60000} * ${#threads[@]} / 1000 + 180)) ${INV_VM:-} -cp @APP@ Invariants "${INV_MS:-60000}" "${threads[@]}" "/$name/" 2>&1 < /dev/null); code=$?
  # The name picks every case that holds it, so more than one line may come.
  if [ $code = 0 ] && grep -aq '^wrong 0' <<< "$out" && grep -aqF "$name " <<< "$out"; then right=$((right + 1)); echo "ok $name"; else wrong=$((wrong + 1)); echo "WRONG $name | exit $code | $(tail -3 <<< "$out" | tr '\n' ' ' | cut -c1-300)"; fi
done < <(env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS "$DESKTOP_JAVA/bin/java" -cp "$root/app" Invariants 1 2 2> /dev/null | sed -n 's/ 2 \(ok\|WRONG.*\)$//p')
echo "shard $k/$n: $right ok, $wrong wrong"
