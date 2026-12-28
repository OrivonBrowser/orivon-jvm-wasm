#!/bin/bash
# fetch.sh [folder]: makes the I2P install the site and the tests use, in [folder] (default: ./i2p beside this script),
# out of the I2P project's own container image, pinned by digest, and lays config/ over it. Needs docker, python3 and a
# javac of Java 17 or newer (JAVA_HOME, else PATH).
# Every file taken from the image is checked against SHA256SUMS. No file of I2P is committed.
set -eu
IMAGE=geti2p/i2p@sha256:a2569d38e31f56934c6b2c6842ad1b0f1435218645140532ddf5ec0a51dd1e29 # tag i2p-2.14.1
here=$(cd "$(dirname "$0")" && pwd)
out=${1:-$here/i2p}
[ ! -e "$out" ] || { echo "$out is there already: remove it first" >&2; exit 1; }
tmp=$(mktemp -d)
box=
trap 'rm -rf "$tmp"; [ -z "$box" ] || docker rm "$box" >/dev/null' EXIT
docker pull -q "$IMAGE" >/dev/null
box=$(docker create "$IMAGE")
docker cp "$box:/i2p/." "$tmp/i2p"
# What a tab has no use for: the start scripts and the wrapper's settings, the eepsite, and the webapps and
# settings of what config/ does not start.
(cd "$tmp/i2p" && rm -rf i2prouter runplain.sh postinstall.sh wrapper.config scripts man eepget eepsite eepsite-jetty9.3 \
  INSTALL-headless.txt i2psnark.config webapps/i2psnark.war webapps/susimail.war webapps/susidns.war webapps/jsonrpc.war)
(cd "$tmp/i2p" && sha256sum --quiet --strict -c "$here/SHA256SUMS")
listed=$(wc -l < "$here/SHA256SUMS"); found=$(find "$tmp/i2p" -type f | wc -l)
[ "$listed" = "$found" ] || { echo "the image holds $found files, SHA256SUMS lists $listed" >&2; exit 1; }
cp "$here"/config/*.config "$tmp/i2p/"
# "java -jar start.jar" is the whole start command. router.jar's own Class-Path lacks the console and the tunnels, and
# orivon-jvm-wasm starts a jar: this one names every jar of lib/, and holds start/Start.java, which starts the router.
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" --release 17 -cp "$tmp/i2p/lib/router.jar" -d "$tmp/start" "$here/start/Start.java"
python3 -I - "$tmp/i2p" "$tmp/start/Start.class" <<'PY'
import os, sys, zipfile
base, start = sys.argv[1:3]
def wrapped(line):
    data = line.encode()
    return b'\r\n '.join([data[:72]] + [data[i:i + 71] for i in range(72, len(data), 71)])
jars = ' '.join(f'lib/{n}' for n in sorted(os.listdir(os.path.join(base, 'lib'))))
lines = ['Manifest-Version: 1.0', 'Main-Class: Start', f'Class-Path: {jars}', 'Enable-Native-Access: ALL-UNNAMED']
with zipfile.ZipFile(os.path.join(base, 'start.jar'), 'w') as z:
    z.writestr(zipfile.ZipInfo('META-INF/MANIFEST.MF', (1980, 1, 1, 0, 0, 0)), b''.join(wrapped(l) + b'\r\n' for l in lines) + b'\r\n')
    z.writestr(zipfile.ZipInfo('Start.class', (1980, 1, 1, 0, 0, 0)), open(start, 'rb').read())
PY
mv "$tmp/i2p" "$out"
echo "I2P 2.14.1 in $out"
