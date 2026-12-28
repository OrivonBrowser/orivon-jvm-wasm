#!/bin/bash
# wire.sh up | down: a small internet on this computer, for a browser that refuses 127.0.0.1 and home addresses to a site allowed
# "any computer on the internet". Network namespaces on one bridge, with nothing beyond it: i2ptab holds the browser (45.10.10.1),
# i2p0 to i2p5 one router of testnet.py each (45.<20+i>.10.2; I2P takes no two routers of one /16 into a tunnel). Needs root and iproute2.
#
#   ./wire.sh up
#   ip netns exec i2p1 python3 -I testnet.py --run 'ip netns exec i2p{i}' --address '45.2{i}.10.2' --join-address 45.10.10.1 ...
#   ip netns exec i2ptab <the browser>
set -eu
names=(i2ptab i2p0 i2p1 i2p2 i2p3 i2p4 i2p5)
if [ "${1:-}" = down ]; then for n in "${names[@]}" i2pwire; do ip netns del "$n" 2>/dev/null || true; done; exit 0; fi
[ "${1:-}" = up ] || { echo "usage: wire.sh up | down" >&2; exit 2; }
ip netns add i2pwire; ip -n i2pwire link add br0 type bridge; ip -n i2pwire link set br0 up
for n in "${names[@]}"; do
  case $n in i2ptab) address=45.10.10.1 ;; *) address=45.2${n#i2p}.10.2 ;; esac
  ip netns add "$n"
  ip -n "$n" link add eth0 type veth peer name "$n" netns i2pwire
  ip -n i2pwire link set "$n" master br0 up
  ip -n "$n" address add "$address/16" dev eth0
  ip -n "$n" link set lo up; ip -n "$n" link set eth0 up
  ip -n "$n" route add default dev eth0  # every other address is asked for on the wire
done
