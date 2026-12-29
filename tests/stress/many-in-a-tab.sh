#!/usr/bin/env bash
# many-in-a-tab.sh <runs> <folder of classes> <java arguments>...: one program again and again in ONE tab of Orivon with Chromium's sandbox, and after each run what
# the page's process has mapped (VmData), its limit, and how many Workers it has. A site that starts Java again and again needs these to stay where they were. Linux.
set -u
runs=${1:?runs} classes=${2:?a folder of classes}; shift 2; here=$(cd "$(dirname "$0")" && pwd)
: "${JAVA_WASM:?}" "${JAVA_HOME_IMAGE:?}" "${SHIM:?}" "${ORIVON:?}"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
d=$(mktemp -d "${TMPDIR:-/tmp}/many-in-a-tab.XXXXXX"); chmod 777 "$d"; mkdir -p "$d"/root/{app,work,tmp,home} "$d/state"; chmod 777 "$d/state"; cp -r "$classes/." "$d/root/app"
export LAUNCH_TAB=1 TAB_SANDBOX=1 TAB_MAX=1 TAB_RUNS=1000 TAB_STATE=$d/state
below () { echo "$1"; for c in $(pgrep -P "$1"); do below "$c"; done; }
for i in $(seq "$runs"); do
  "$here/../launch.sh" "$d/root" 300 "$@" > "$d/out" 2> "$d/err"; code=$?; mb=0 told=
  for p in $(below "$(sed -n 's/.*"pid":\([0-9]*\).*/\1/p' "$d/state/server.json")"); do
    tr '\0' ' ' 2> /dev/null < "/proc/$p/cmdline" | grep -q -- --type=renderer || continue
    n=$(awk '/^VmData/ {print int($2 / 1024)}' "/proc/$p/status" 2> /dev/null)
    [ "${n:-0}" -gt $mb ] && { mb=$n; told="$mb MB mapped of $(awk '/^Max data size/ {print ($4 == "unlimited" ? $4 : $4 / 1048576 " MB")}' "/proc/$p/limits"), $(ps -T -o comm= -p "$p" | grep -c DedicatedWorker) Workers"; }
  done
  echo "run $i: exit $code, $told$(grep -a '^\[tab\]' "$d/err" | sed 's/^/, /')"
done
node "$here/../tab/client.mjs" --stop > /dev/null 2>&1; rm -rf "$d"
