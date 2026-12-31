#!/usr/bin/env bash
# mutate-left.sh <k> <n>: shard k of n (from 0) of the changes on purpose (mutate.py) that have been tried only with the quickest programs, or never, against every program
# that runs into each. One line a change in $MUTATE_OUT/result-<k>-<n>.txt; run again, it goes on; exit 0. Needs what mutate.py needs.
# The numbers are those of `mutate.py list` for the sources they were written for: with others it stops (compiler-changes-left.list.sha).
set -eu
here=$(cd "$(dirname "$0")" && pwd); checks=$here/../notes/checks; k=${1:?k} n=${2:?n}
out=${MUTATE_OUT:-$JV_ROOT/mutate}; export MUTATE_OUT=$out; mkdir -p "$out"
# The programs that start others need it.
export JSPAWNHELPER=${JSPAWNHELPER:-$(dirname "${JAVA_WASM:?}")/jspawnhelper.wasm}
[ "$(python3 "$here/mutate.py" list | sha256sum | cut -c1-16)" = "$(cat "$checks/compiler-changes-left.list.sha")" ] || { echo "the sources are not those the numbers are of: number the changes again" >&2; exit 2; }
[ -e "$out/java.wasm" ] || python3 "$here/mutate.py" build
python3 "$here/mutate.py" reach
seed=$checks/compiler-changes-left-$k-$n.txt; [ -e "$seed" ] || seed=$checks/compiler-changes-left.txt
[ -e "$out/result-$k-$n.txt" ] || cp "$seed" "$out/result-$k-$n.txt"
python3 "$here/mutate.py" run "$k" "$n" "@$checks/compiler-changes-left.ids"
