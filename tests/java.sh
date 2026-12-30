#!/usr/bin/env bash
# java.sh <java arguments>...: our Java on the WASIX host as a plain command, for whoever starts Java himself:
#   node tests/bench/run.js --engine "ours=$PWD/tests/java.sh"       FUZZ_CMD=$PWD/tests/java.sh tests/fuzz/fuzz.sh 100
# JAVA_ROOT is the folder that is `/` for the program: it holds usr/lib/jvm/orivon (port/image.sh makes it) and whatever Java is to read,
# such as the classes (BENCH_CLASSES, FUZZ_BUILD). In an argument, and for the working folder, a path inside it is given as this machine
# has it. SHIM is the host's checkout; NODE_FLAGS go to Node.
# LAUNCH_TAB=1: in a tab of Orivon ($ORIVON) in place of Node (tab/README.md). The files the arguments name, and the class path's, are
# then given as files the site ships, which are read-only; TAB_LOG=<file> takes a line about each run.
set -u
: "${JAVA_ROOT:?JAVA_ROOT: the folder holding usr/lib/jvm/orivon}" "${SHIM:?SHIM: the host checkout}"
h=/usr/lib/jvm/orivon here=/; [ "$PWD" = "$JAVA_ROOT" ] || case $PWD in "$JAVA_ROOT"/*) here=${PWD#"$JAVA_ROOT"} ;; esac
mkdir -p "$JAVA_ROOT/tmp" "$JAVA_ROOT/home"
if [ "${LAUNCH_TAB:-}" = 1 ] || [ -n "${LAUNCH_SAVE:-}" ]; then
  given=() path=no
  # Where a path is part of an argument (-Dx=/a, @/a, /a:/b) it is taken out of it; a class path may also be relative.
  for a in "$@"; do
    IFS=':=,@' read -r -a parts <<< "$a"
    for p in ${parts[@]+"${parts[@]}"}; do
      case $p in
        "$JAVA_ROOT"/usr/*) ;;
        "$JAVA_ROOT"/*) given+=("${p#"$JAVA_ROOT"}") ;;
        /*) [ $path = yes ] && [ -e "$JAVA_ROOT$p" ] && given+=("$p") ;;
        *) [ $path = yes ] && [ -e "$PWD/$p" ] && { p=$(cd "$PWD" && realpath -s "$p"); given+=("${p#"$JAVA_ROOT"}"); } ;;
      esac
    done
    case $a in -cp | -classpath | --class-path | -jar | -p | --module-path) path=yes ;; *) path=no ;; esac
  done
  names=(); for p in ${given[@]+"${given[@]}"}; do names+=(--only "${p:-/}" --site "${p:-/}"); done
  export JAVA_WASM=${JAVA_WASM:-$JAVA_ROOT$h/bin/java} JAVA_HOME_IMAGE=${JAVA_HOME_IMAGE:-$JAVA_ROOT$h}
  tests=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
  asked=(--root "$JAVA_ROOT" --cwd "$here" --only /tmp ${names[@]+"${names[@]}"} --env JAVA_HOME=$h --env HOME=/home --env TMPDIR=/tmp --env "PWD=$here"
    --env LANG=C.UTF-8 --env TZ=UTC --env PATH=$h/bin:/usr/bin:/bin --env ORIVON_PREEMPT=0 -- -XX:+UseSerialGC -Xmx512m -Xss1m "${@//"$JAVA_ROOT"/}")
  if [ -n "${LAUNCH_SAVE:-}" ]; then
    kept=$LAUNCH_SAVE/$(node "$tests/tab/save.mjs" "$LAUNCH_SAVE" "${asked[@]}") && cat > "$kept.in" || exit 125
    LAUNCH_SAVE='' bash "$tests/java.sh" "$@" < "$kept.in" | tee "$kept.out"
    status=${PIPESTATUS[0]}; echo "$status" > "$kept.status"; exit "$status"
  fi
  exec node "$tests/tab/client.mjs" "${asked[@]}"
fi
# shellcheck disable=SC2086
exec node --experimental-wasm-exnref ${NODE_FLAGS:-} "$SHIM/scripts/wasix-run.mjs" --dir "$JAVA_ROOT" --cwd "$here" --path $h/bin/java --argv0 $h/bin/java \
  --env JAVA_HOME=$h --env HOME=/home --env TMPDIR=/tmp --env "PWD=$here" --env LANG=C.UTF-8 --env TZ=UTC ${ORIVON_TRAP_ON_ASSERT:+--env ORIVON_TRAP_ON_ASSERT=1} --env PATH=$h/bin:/usr/bin:/bin \
  "$JAVA_ROOT$h/bin/java" -Xmx512m -Xss1m "${@//"$JAVA_ROOT"/}"
