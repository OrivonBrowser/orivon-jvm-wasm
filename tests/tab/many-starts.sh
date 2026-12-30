#!/usr/bin/env bash
# many-starts.sh [<runs>]: ManyStarts.java again and again (60 times) in ONE tab of Orivon with Chromium's sandbox, which holds 8 GB of addresses.
# TAB_SANDBOX=0: without it. Prints a line for each run in which a Java did not start; status 1 if there was one. The settings are those of ../java.sh, JAVA_ROOT among them.
set -u
here=$(cd "$(dirname "$0")" && pwd); runs=${1:-60}; : "${DESKTOP_JAVA:?}" "${JAVA_ROOT:?}" "${ORIVON:?}"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS
mkdir -p "$JAVA_ROOT/many"; "$DESKTOP_JAVA/bin/javac" -d "$JAVA_ROOT/many" "$here/ManyStarts.java" || exit 2
export LAUNCH_TAB=1 TAB_SANDBOX=${TAB_SANDBOX:-1} TAB_MAX=1 TAB_RUNS=$((runs + 1)) TAB_STATE=${TAB_STATE:-$(mktemp -d)}
bad=0
for ((i = 1; i <= runs; i++)); do
  out=$(cd "$JAVA_ROOT/many" && timeout 120 bash "$here/../java.sh" -cp "$JAVA_ROOT/many" ManyStarts 2>&1 | grep -v '^\[' | head -c 300)
  [ "$out" = "4 of 4" ] || { bad=$((bad + 1)); echo "run $i: ${out:-nothing}"; }
done
node "$here/client.mjs" --stop
echo "$bad of $runs runs had a Java that did not start"; [ $bad = 0 ]
