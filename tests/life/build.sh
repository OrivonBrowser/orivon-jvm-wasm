#!/usr/bin/env bash
# build.sh <out folder> [<name>...]: the sites the programs of tests/life open, made as a developer makes one: <out>/life, <out>/draw (with a window) and <out>/bench (tests/bench for hours), each with dist/.
# EXTRA: more files for the site, such as a program in C.
# DESKTOP_JAVA, and PACKAGES: what npm installs beside orivon-sdk, the tarball of orivon-jvm-wasm (packaging/make.mjs, then npm pack).
set -euo pipefail
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS
H=$(cd "$(dirname "$0")" && pwd); O=${1:?usage: build.sh <out folder>}; mkdir -p "$O"; O=$(cd "$O" && pwd)
jar () { # jar <site folder> <sources>...
  local to=$1; shift; rm -rf "$O/classes"; mkdir -p "$O/classes"
  "$DESKTOP_JAVA/bin/javac" -d "$O/classes" -sourcepath "$H/src:$H/../bench/src" "${@/#/$H/src/}"
  "$DESKTOP_JAVA/bin/jar" --create --file "$to/life.jar" --main-class Life --date 2026-01-01T00:00:00Z -C "$O/classes" .
}
site () { # site <name> <sources>...
  local at=$O/$1 name=$1 modules=''; shift; [ -z "${MODULES:-}" ] || modules="\"modules\": [\"$MODULES\"],"
  rm -rf "$at"; mkdir -p "$at"; cp "$H"/site/* ${EXTRA:-} "$at/"; jar "$at" "$@"
  echo "{ \"id\": \"org.example.java-$name\", \"name\": \"Java, $name\", \"framework\": \"html\" }" > "$at/orivon.json"
  cat > "$at/package.json" <<J
{ "name": "java-$name", "version": "1.0.0", "private": true,
  "orivon-jvm": { $modules "net": { "tcp": { "connect": ["127.0.0.1:27700-27799"], "listen": { "local": ["27700-27799"] } } } } }
J
  (cd "$at" && npm i -D --no-audit --no-fund ${SDK:-orivon-sdk} $PACKAGES > ../npm.log 2>&1 && npx orivon-sdk build && npx orivon-sdk check)
}
shift; [ $# -gt 0 ] || set -- life draw bench
for one; do case $one in
  life) site life Life.java Back.java Limits.java Soak.java Ping.java ../../jit/Slots.java ;;
  draw) site draw Life.java Back.java Draw.java ;;
  bench) MODULES=jdk.compiler site bench Life.java BenchLoop.java ;;
esac; done
