#!/bin/bash
# host.sh <dist> <i2p folder> <root>: the router on the WASIX host in Node, as host.sh's neighbours prove it and with the
# arguments the site gives it. <dist> is a release of scripts/dist.sh, <i2p folder> what fetch.sh made, <root> the folder
# that is the program's `/`, kept between runs: its data/ is the router's config folder. A new data/ may be filled first
# (testnet.py --join). Runs until the router ends; SIGTERM ends it as a closed tab does, with no word to Java.
# --members: the router takes a computer whose network cards it cannot list for one with no network, and waits.
# JBIGI=true lets the router ask for its library of big numbers, which `java.wasm` has where it was linked in.
# JAVA_ARGS adds options before the router's. SHIM is a checkout of orivon-shim.
set -euo pipefail
: "${SHIM:?}"; dist=$(cd "$1" && pwd) i2p=$(cd "$2" && pwd); mkdir -p "$3"; root=$(cd "$3" && pwd)
home=/usr/lib/jvm/orivon; h=$root$home
same () { mkdir -p "$2"; cp -al "$1/." "$2/" 2> /dev/null || cp -r "$1/." "$2/"; }
rm -rf "$h" "$root/i2p"; mkdir -p "$h" "$root"/{data,tmp,home}
same "$dist/jdk" "$h"; same "$i2p" "$root/i2p"
mkdir -p "$h/bin"; cp "$dist/java.wasm" "$h/bin/java"; cp "$dist/jspawnhelper.wasm" "$h/lib/jspawnhelper"; chmod +x "$h/bin/java" "$h/lib/jspawnhelper"
exec node --experimental-wasm-exnref "$SHIM/scripts/wasix-run.mjs" --members --dir "$root" --cwd / --path "$home/bin/java" --argv0 "$home/bin/java" \
  --env "JAVA_HOME=$home" --env HOME=/home --env TMPDIR=/tmp --env PWD=/ --env LANG=C.UTF-8 --env "PATH=$home/bin:/usr/bin:/bin" \
  "$dist/java.wasm" -Xmx512m -Xss1m ${JAVA_ARGS:-} -Djava.awt.headless=true -Djbigi.enable=${JBIGI:-false} \
  -Di2p.dir.base=/i2p -Di2p.dir.config=/data -Di2p.dir.temp=/dev/shm -jar /i2p/start.jar
