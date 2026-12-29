#!/usr/bin/env bash
# all.sh <k> <n>: the k-th of n shares of every program of apps.json, each on desktop Java, then ours in Node with and without the compiler,
# then, where ORIVON is set, in a tab of Orivon with Chromium's sandbox. One line a run, lines in $APPS_RESULTS as JSON. Exits 0 whatever
# the answers are: the lines are the result. APPS_ENGINES (desktop jit int tab) picks some of the four; report.py makes the table of them.
# Environment: what run.sh takes.
set -u
cd "$(dirname "$0")/../.." || exit 1
k=${1:?share} n=${2:?of} engines=${APPS_ENGINES:-desktop jit int tab}
export APPS_RESULTS=${APPS_RESULTS:-$PWD/apps-$k-of-$n.jsonl}
for name in $(python3 -c 'import json,sys;print(*[a["name"] for a in json.load(open("tests/apps/apps.json"))][int(sys.argv[1])%int(sys.argv[2])::int(sys.argv[2])])' "$k" "$n"); do
  for e in $engines; do
    case $e in
      tab) [ -n "${ORIVON:-}" ] || continue
        LAUNCH_TAB=1 TAB_SANDBOX=1 TAB_MAX=1 LAUNCH_TAB_FRESH=1 python3 tests/apps/run.py --engines jit "$name" | sed 's/^\([^ ]*\) jit /\1 tab /' ;;
      *) python3 tests/apps/run.py --engines "$e" "$name" ;;
    esac
  done
done
exit 0
