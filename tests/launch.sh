#!/usr/bin/env bash
# launch.sh <root> <seconds> <java arguments>...: one start of Java, for run.sh and jtreg/run.py, the one place that knows how.
# <root> holds app/ (what is run), work/ (the working folder), tmp/ and home/. In an argument, @APP@ is where app/ is seen.
# With LAUNCH_JAVA that command runs here, in this machine's own file system; without it ours runs on the WASIX host, where
# <root> is `/` (JAVA_WASM, JAVA_HOME_IMAGE, JSPAWNHELPER, SHIM as run.sh says). Standard input and output are the program's.
# LAUNCH_OPTIONS: more options for the virtual machine of ours, such as -XX:-UseWasmJIT; the Java programs it starts get them too.
# LAUNCH_MEMBERS=1: with the newer members of the browser's network, which multicast needs.
# LAUNCH_TAB=1: ours runs in a tab of Orivon ($ORIVON) in place of Node, with everything else the same (tab/README.md). The page's
# console and the browser's log go to tab.log beside <root>. LAUNCH_SAVE=<folder>: keeps there what this start was given and what it
# answered, for tab/replay.mjs.
# ORIVON_TRAP_ON_ASSERT=1: a fastdebug Java ends at a failed assert with the names of the functions it stood in.
# 124 or 137: the time ran out.
set -u
root=$1 seconds=$2; shift 2
if [ -n "${LAUNCH_JAVA:-}" ]; then
  cd "$root/work" || exit 125
  limit=$(command -v timeout) || exit 125  # on a Mac it is in none of the folders the program is given
  exec env -i PATH="$DESKTOP_JAVA/bin:/usr/bin:/bin" JAVA_HOME="$DESKTOP_JAVA" HOME="$root/home" TMPDIR="$root/tmp" LANG=C.UTF-8 TZ=UTC \
    "$limit" -k 5 "$seconds" $LAUNCH_JAVA "-Djava.io.tmpdir=$root/tmp" "${@//@APP@/$root/app}"
fi
# What these options say, the defaults below do not say again: they would win, or a second collector would end Java. Nor may they name another
# collector than the arguments do.
defaults=()
[[ " ${LAUNCH_OPTIONS:-}" == *" -Xmx"* ]] || defaults+=(-Xmx512m)
[[ " ${LAUNCH_OPTIONS:-}" == *" -Xss"* ]] || defaults+=(-Xss1m)
case "$*" in *-XX:+Use*GC*) LAUNCH_OPTIONS=$(sed -E 's/-XX:\+Use[A-Za-z0-9]*GC( |$)//g' <<< "${LAUNCH_OPTIONS:-}") ;; esac
if [ "${LAUNCH_TAB:-}" = 1 ] || [ -n "${LAUNCH_SAVE:-}" ]; then
  here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
  # Git's bash for Windows would make a path of this computer of each path of the program.
  command -v cygpath > /dev/null && { export MSYS2_ARG_CONV_EXCL='*'; root=$(cygpath -m "$root") here=$(cygpath -m "$here"); }
  # A site's own files are read-only; TAB_APP=own gives a program that writes into app/ the site's private files in their place.
  site=(--site /app); [ "${TAB_APP:-}" = own ] && site=()
  asked=(${site[@]+"${site[@]}"} --root "$root" --seconds "$seconds" --cwd /work --log "$root/../tab.log" --env JAVA_HOME=/usr/lib/jvm/orivon --env HOME=/home --env TMPDIR=/tmp
    --env PWD=/work --env LANG=C.UTF-8 --env TZ=UTC --env PATH=/usr/lib/jvm/orivon/bin:/usr/bin:/bin --env ORIVON_PREEMPT=0 ${LAUNCH_OPTIONS:+--env "JDK_JAVA_OPTIONS=$LAUNCH_OPTIONS"} -- "${defaults[@]}" "${@//@APP@//app}")
  if [ -n "${LAUNCH_SAVE:-}" ]; then
    kept=$LAUNCH_SAVE/$(node "$here/tab/save.mjs" "$LAUNCH_SAVE" "${asked[@]}") && cat > "$kept.in" || exit 125
    LAUNCH_SAVE='' bash "$here/launch.sh" "$root" "$seconds" "$@" < "$kept.in" | tee "$kept.out"
    status=${PIPESTATUS[0]}; echo "$status" > "$kept.status"; exit "$status"
  fi
  exec node "$here/tab/client.mjs" "${asked[@]}"
fi
home=/usr/lib/jvm/orivon h=$root/usr/lib/jvm/orivon
mkdir -p "$h"; cp -al "$JAVA_HOME_IMAGE/." "$h/" 2> /dev/null || cp -r "$JAVA_HOME_IMAGE/." "$h/"
# Modes as a site ships files (0644): the launcher itself marks what Java starts.
mkdir -p "$h/bin" "$h/lib"; rm -f "$h/bin/java"; cp -al "$JAVA_WASM" "$h/bin/java" 2> /dev/null || cp "$JAVA_WASM" "$h/bin/java";
[ -f "${JSPAWNHELPER:-}" ] && { rm -f "$h/lib/jspawnhelper"; cp "$JSPAWNHELPER" "$h/lib/jspawnhelper"; }
exec timeout -k 5 "$seconds" node --experimental-wasm-exnref "$SHIM/scripts/wasix-run.mjs" ${LAUNCH_MEMBERS:+--members} --dir "$root" --cwd /work --path "$home/bin/java" --argv0 "$home/bin/java" \
  --env "JAVA_HOME=$home" --env HOME=/home --env TMPDIR=/tmp --env PWD=/work --env LANG=C.UTF-8 --env TZ=UTC ${ORIVON_TRAP_ON_ASSERT:+--env ORIVON_TRAP_ON_ASSERT=1} --env "PATH=$home/bin:/usr/bin:/bin" --env ORIVON_PREEMPT=0 ${LAUNCH_OPTIONS:+--env "JDK_JAVA_OPTIONS=$LAUNCH_OPTIONS"} \
  "$JAVA_WASM" "${defaults[@]}" "${@//@APP@//app}"
