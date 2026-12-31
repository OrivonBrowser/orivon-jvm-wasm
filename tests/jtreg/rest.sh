#!/usr/bin/env bash
# rest.sh <k> <n>: of OpenJDK's suites that no run has finished, the shares number k, k+n, k+2n... (k from 0), one after the other; rest.sh list names all of them.
# A share is one call of all.sh and takes about 50 minutes on 3 cores. Set what all.sh asks for (README.md); results are all.sh's lines in $OUT. Exit 0 once every share has answered.
#   hotspot/jtreg/runtime: 2 to 15 of 16 (all shares of gc have run)
#   jdk/:tier1: 2 to 31 of 32          jdk/:tier2: all 64
set -u
here=$(cd "$(dirname "$0")" && pwd)
units () {
  for i in $(seq 2 15); do echo "hotspot/jtreg/runtime $i 16"; done
  for i in $(seq 2 31); do echo "jdk/:tier1 $i 32"; done
  for i in $(seq 0 63); do echo "jdk/:tier2 $i 64"; done
}
[ "${1:-}" = list ] && { units; exit 0; }
k=${1:?k or list} n=${2:?n}; status=0
while read -r suite share of; do
  echo "== $suite $share of $of"
  ONE_OF=${ONE_OF:-1} TIMEOUT=${TIMEOUT:-5} "$here/all.sh" "$suite" "$share" "$of" < /dev/null || status=1
done < <(units | awk -v k="$k" -v n="$n" '(NR - 1) % n == k')
exit $status
