#!/usr/bin/env bash
# launch.sh <root> <seconds> <java arguments>...: one start of Java, for run.sh and jtreg/run.py, the one place that knows how.
# <root> holds app/ (what is run), work/ (the working folder), tmp/ and home/. In an argument, @APP@ is where app/ is seen.
# With LAUNCH_JAVA that command runs here, in this machine's own file system; without it ours runs on the WASIX host, where
# <root> is `/` (JAVA_WASM, JAVA_HOME_IMAGE, JSPAWNHELPER, SHIM as run.sh says). Standard input and output are the program's.
# LAUNCH_OPTIONS: more options for the virtual machine of ours, such as -XX:-UseWasmJIT; the Java programs it starts get them too.
# LAUNCH_MEMBERS=1: with the newer members of the browser's network, which multicast needs.
# 124 or 137: the time ran out.
set -u
root=$1 seconds=$2; shift 2
if [ -n "${LAUNCH_JAVA:-}" ]; then
  cd "$root/work" || exit 125
  exec env -i PATH="$DESKTOP_JAVA/bin:/usr/bin:/bin" JAVA_HOME="$DESKTOP_JAVA" HOME="$root/home" TMPDIR="$root/tmp" LANG=C.UTF-8 TZ=UTC \
    timeout -k 5 "$seconds" $LAUNCH_JAVA "-Djava.io.tmpdir=$root/tmp" "${@//@APP@/$root/app}"
fi
home=/usr/lib/jvm/orivon h=$root/usr/lib/jvm/orivon
mkdir -p "$h"; cp -al "$JAVA_HOME_IMAGE/." "$h/" 2> /dev/null || cp -r "$JAVA_HOME_IMAGE/." "$h/"
# Modes as a site ships files (0644): the launcher itself marks what Java starts.
mkdir -p "$h/bin" "$h/lib"; rm -f "$h/bin/java"; cp -al "$JAVA_WASM" "$h/bin/java" 2> /dev/null || cp "$JAVA_WASM" "$h/bin/java";
[ -f "${JSPAWNHELPER:-}" ] && { rm -f "$h/lib/jspawnhelper"; cp "$JSPAWNHELPER" "$h/lib/jspawnhelper"; }
exec timeout -k 5 "$seconds" node --experimental-wasm-exnref "$SHIM/scripts/wasix-run.mjs" ${LAUNCH_MEMBERS:+--members} --dir "$root" --cwd /work --path "$home/bin/java" --argv0 "$home/bin/java" \
  --env "JAVA_HOME=$home" --env HOME=/home --env TMPDIR=/tmp --env PWD=/work --env LANG=C.UTF-8 --env TZ=UTC --env "PATH=$home/bin:/usr/bin:/bin" --env ORIVON_PREEMPT=0 ${LAUNCH_OPTIONS:+--env "JDK_JAVA_OPTIONS=$LAUNCH_OPTIONS"} \
  "$JAVA_WASM" -XX:+UseSerialGC -Xmx512m -Xss1m "${@//@APP@//app}"
