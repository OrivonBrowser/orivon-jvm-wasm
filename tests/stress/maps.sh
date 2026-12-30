#!/usr/bin/env bash
# maps.sh <threads> [seconds] [calls deep]: what a tab of Orivon maps while Java holds that many threads (maps/Hold.java). Linux, as root or the tab's user.
# A line for each sample of the tab's process: threads, VmData (MB: what the kernel holds to RLIMIT_DATA, private writable memory, touched or not),
# resident MB. At the highest sample the mappings by size, in $MAPS_OUT. The variables are those of ../run.sh and tab/README.md.
#   DATA_MB=<n>   lowers the limit of the tab to that once it is there; it cannot be raised (8192 was seen on a computer of 15 GB)
#   MAPS_VM       options for Java
set -u
here=$(cd "$(dirname "$0")" && pwd); n=${1:?threads} s=${2:-3} deep=${3:-300}
export LAUNCH_TAB=1 TAB_SANDBOX=${TAB_SANDBOX:-1}
out=${MAPS_OUT:-/tmp/maps}; mkdir -p "$out"
root=$(mktemp -d "${TMPDIR:-/tmp}/maps.XXXXXX"); trap 'rm -rf "$root"' EXIT; mkdir -p "$root"/{app,work,tmp,home}
"$DESKTOP_JAVA/bin/javac" -d "$root/app" "$here/maps/Hold.java" 2> /dev/null || exit 2
# The tab: the renderer with the most threads that is not older than this run's browser.
tab () { for p in $(pgrep -f -- '--type=renderer'); do echo "$(awk '/^Threads/{print $2}' /proc/"$p"/status 2> /dev/null) $p"; done | sort -rn | head -1 | cut -d' ' -f2; }
"$here/../launch.sh" "$root" 600 ${MAPS_VM:-} -cp @APP@ Hold "$n" "$s" "$deep" "${STEP:-50}" > "$out/out" 2> "$out/err" & run=$!
most=0 lowered=''
while kill -0 $run 2> /dev/null; do
  p=$(tab); [ -n "$p" ] || { sleep 0.3; continue; }
  read -r t d r < <(awk '/^Threads/{t=$2}/^VmData/{d=$2}/^VmRSS/{r=$2}END{print t, int(d/1024), int(r/1024)}' /proc/"$p"/status 2> /dev/null)
  [ -n "${t:-}" ] && [ "${t:-0}" -gt 14 ] && {
    [ -n "${DATA_MB:-}" ] && [ "$lowered" != "$p" ] && { lowered=$p; runuser -u "$(stat -c %U "/proc/$p")" -- prlimit --pid "$p" --data=$((DATA_MB << 20)):$((DATA_MB << 20)) || echo "LIMIT NOT SET"; }
    echo "$t threads, VmData $d MB, resident $r MB, $(grep 'Max data' /proc/"$p"/limits | awk '{print ($4 ~ /^[0-9]+$/) ? $4/1048576 " MB limit" : $4}')"
    [ "$d" -gt "$((most + 40))" ] && { most=$d; cp /proc/"$p"/smaps "$out/smaps" 2> /dev/null; }; }
  sleep "${EVERY:-0.5}"
done | awk '$1 != last { print; last = $1 }' | tee "$out/samples"
wait $run; echo "exit $?"; cat "$out/out"; grep -a '\[tab\]\|Exception\|Error' "$out/err" | head -5
