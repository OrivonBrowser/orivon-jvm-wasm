#!/usr/bin/env bash
# narrow.sh <k> <n>: a fault that comes once in many runs of some random programs, under one change of the options at a time: the rows of the table
# below that fall to share k of n (from 0), one after another. A row where nothing went wrong says something only beside the number of its runs.
#   What again.sh asks for; NARROW_MINUTES (18) for each row
set -u
here=$(cd "$(dirname "$0")" && pwd); k=${1:?share} n=${2:?of how many}; at=0
B=$FUZZ_BUILD
while IFS='|' read -r name options range extra; do
  [ -n "$name" ] || continue
  if [ $((at++ % n)) = "$k" ]; then
    echo "NARROW $name: programs $range, $options ${extra:-as it is}"
    FUZZ_BUILD=$B/$name AGAIN_OUT=$B/$name/kept AGAIN_OPTIONS=$extra bash "$here/again.sh" "$options" "$range" "${NARROW_MINUTES:-18}" 2>&1 < /dev/null | grep -aE 'AGAIN|again|answers the same' | sed "s/^/NARROW $name: /" | cut -c1-600
  fi
done <<'ROWS'
crash-alone|inline|2251-2251|
crash-four|inline|2249-2252|
crash-four-nocopy|inline|2249-2252|-XX:-WasmJITInline
crash-four-loops|inline|2249-2252|-XX:WasmJITCallThreshold=1000000000
crash-four-calls|inline|2249-2252|-XX:WasmJITLoopThreshold=1000000000
crash-four-off|inline|2249-2252|-XX:-UseWasmJIT
crash-four-fewgc|inline|2249-2252|-Xmn64m
wrong-alone|eager|2241-2241|
wrong-nocopy|eager|2241-2241|-XX:-WasmJITInline
wrong-calls|eager|2241-2241|-XX:WasmJITLoopThreshold=1000000000
wrong-off|eager|2241-2241|-XX:-UseWasmJIT
wrong-fewgc|eager|2241-2241|-Xmn64m
ROWS
