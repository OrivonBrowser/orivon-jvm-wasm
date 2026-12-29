#!/usr/bin/env bash
# java.sh <java arguments>...: our Java on the WASIX host as a plain command, for whoever starts Java himself:
#   node tests/bench/run.js --engine "ours=$PWD/tests/java.sh"       FUZZ_CMD=$PWD/tests/java.sh tests/fuzz/fuzz.sh 100
# JAVA_ROOT is the folder that is `/` for the program: it holds usr/lib/jvm/orivon (port/image.sh makes it) and whatever Java is to read,
# such as the classes (BENCH_CLASSES, FUZZ_BUILD). In an argument, and for the working folder, a path inside it is given as this machine
# has it. SHIM is the host's checkout; NODE_FLAGS go to Node.
set -u
: "${JAVA_ROOT:?JAVA_ROOT: the folder holding usr/lib/jvm/orivon}" "${SHIM:?SHIM: the host checkout}"
h=/usr/lib/jvm/orivon here=/; [ "$PWD" = "$JAVA_ROOT" ] || case $PWD in "$JAVA_ROOT"/*) here=${PWD#"$JAVA_ROOT"} ;; esac
mkdir -p "$JAVA_ROOT/tmp" "$JAVA_ROOT/home"
# shellcheck disable=SC2086
exec node --experimental-wasm-exnref ${NODE_FLAGS:-} "$SHIM/scripts/wasix-run.mjs" --dir "$JAVA_ROOT" --cwd "$here" --path $h/bin/java --argv0 $h/bin/java \
  --env JAVA_HOME=$h --env HOME=/home --env TMPDIR=/tmp --env "PWD=$here" --env LANG=C.UTF-8 --env TZ=UTC --env PATH=$h/bin:/usr/bin:/bin \
  "$JAVA_ROOT$h/bin/java" -XX:+UseSerialGC -Xmx512m -Xss1m "${@//"$JAVA_ROOT"/}"
