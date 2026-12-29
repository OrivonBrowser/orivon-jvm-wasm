#!/usr/bin/env bash
# shard.sh <k> <n>: the k-th of n shares (from 1) of run.py, exit 0 whatever the answers are: one line for each case that differs, one for each way.
# BYTES: more for run.py, such as "--families flow,knot --seeds 1-5000 --ways eager,late". In a tab: tests/tab/shard.sh script:bytecode/shard.sh <k> <n>.
set -u
# shellcheck disable=SC2086
python3 "$(cd "$(dirname "$0")" && pwd)/run.py" --out "${OUT:-${TMPDIR:-/tmp}}/bytecode-$1-$2" --shard "$1/$2" ${BYTES:-}
exit 0
