#!/usr/bin/env bash
# The bin/java of the JDK jtreg tests: starts our Java on the WASIX host with this machine's paths, which setup.sh makes the program's
# own. jtreg gives a test a clean environment, so what this needs comes from setup.sh's file, and the rest goes on to the program.
. /jt/conf
pass=(); while IFS= read -r -d '' e; do case ${e%%=*} in PATH|HOME|PWD|OLDPWD|SHLVL|_|JAVA_HOME|TMPDIR|TZ|JAVA_WASM|JAVA_HOME_IMAGE|ORIVON|SHIM|JTREG_ROOT|JTREG_TAB|NODE_OPTIONS|LAUNCH*|*PROXY|*proxy) ;; *) pass+=(--env "$e") ;; esac; done < <(env -0)
# How many threads HotSpot's compilers take is asked of ours too in compiler/, and it ends at the question: it has neither. The rest of the test stands.
# A heap larger than 4 GB of addresses hold becomes the largest there is.
if [ "${ORIVON_PRETEND:-}" = 1 ]; then for a in "$@"; do shift; case $a in -XX:CICompilerCount=* | -XX:?CICompilerCountPerCPU) ;; -Xmx[2-9]g | -Xmx[2-9]G | -Xmx1[0-9]g | -Xmx[2-9][0-9][0-9][0-9]m) set -- "$@" -Xmx1800m ;; *) set -- "$@" "$a" ;; esac; done; fi
# Serial is what ours takes by itself; named here, it would tell VMProps that the other collectors are not to be tested.
if [ "${JTREG_TAB:-}" = 1 ]; then
  # In a tab of Orivon (tests/tab/README.md) Java's home has the one name a site gives it. The program gets what its arguments and its class path name: the
  # classes and the sources of the test as files the site ships, what a run wrote as its own: a test may write beside its classes.
  h=/usr/lib/jvm/orivon; args=(); names=()
  for a in "$@" "${CLASSPATH:-}"; do
    IFS=':=,@' read -r -a parts <<< "$a"
    for p in ${parts[@]+"${parts[@]}"}; do case $p in /jt/jdk* | /jt/cjdk* | "$PWD" | "$PWD"/* | /jt | /jt/work | /jt/repo | /jt/repo/test | /jt/repo/test/hotspot/jtreg | /jt/repo/test/jdk) ;; /jt/*) [ -e "$p" ] && names+=("$p") ;; esac; done
  done
  for a in "$@"; do args+=("${a//\/jt\/jdk/$h}"); done
  given=(); while IFS= read -r p; do [ -n "$p" ] && given+=(--only "$p"); case $p in "" | /jt/work/*) ;; *) given+=(--site "$p") ;; esac; done < <(printf '%s\n' ${names[@]+"${names[@]}"} | sort -u)
  pass=("${pass[@]//\/jt\/jdk/$h}")
  export PATH="$(dirname "$NODE"):$PATH:/usr/sbin:/sbin" TAB_LOG=$JTREG_ROOT/tab-runs.log
  exec "$NODE" "$(dirname "$LAUNCH")/tab/client.mjs" --root "$JTREG_ROOT" --cwd "$PWD" --only "$PWD" ${given[@]+"${given[@]}"} --log "$JTREG_ROOT/tab.log" "${pass[@]}" \
    --env JAVA_HOME=$h --env HOME=/home --env TMPDIR=/tmp --env "PWD=$PWD" --env TZ=UTC --env PATH=$h/bin:/usr/bin:/bin --env ORIVON_PREEMPT=0 -- -Xmx512m -Xss1m -XX:-UsePerfData "${args[@]}"
fi
h=/jt/jdk
exec "$NODE" --experimental-wasm-exnref "$SHIM/scripts/wasix-run.mjs" --members --dir "$JTREG_ROOT" --cwd "$PWD" --path $h/bin/java --argv0 $h/bin/java "${pass[@]}" \
  --env JAVA_HOME=$h --env HOME=/home --env TMPDIR=/tmp --env "PWD=$PWD" --env TZ=UTC --env PATH=$h/bin:/usr/bin:/bin --env ORIVON_PREEMPT=0 \
  "$JAVA_WASM" -Xmx512m -Xss1m -XX:-UsePerfData "$@"
