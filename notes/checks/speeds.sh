#!/usr/bin/env bash
# speeds.sh [node|tab|desktop]...: the times notes/docs/java.mdx gives, measured anew, each program ROUNDS (5) times in turn, on a machine with little else to do.
# DIST, SHIM, DESKTOP_JAVA, and ORIVON for the tab, as tests/run.sh and tests/launch.sh say. `start` is a whole Hello, from the command to its exit: in the tab
# without the first one, which opens the browser. notes/checks/speeds.py makes one line of each number: speeds.sh node tab > log; python3 -I notes/checks/speeds.py log
set -u
R=$(cd "$(dirname "$0")/../.." && pwd); : "${DIST:?}" "${SHIM:?}" "${DESKTOP_JAVA:?}"; ROUNDS=${ROUNDS:-5}
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT; mkdir -p "$T"/{app,work,tmp,home}; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
echo 'public class Hello { public static void main(String[] a) { System.out.println("Hello"); } }' > "$T/Hello.java"
"$DESKTOP_JAVA/bin/javac" -d "$T/app" "$T/Hello.java" "$R"/notes/checks/{Speed,Th,FileCalls}.java "$R"/tests/bench/fileio/*.java || exit 1
export JAVA_HOME_IMAGE=$DIST/jdk JSPAWNHELPER=$DIST/jspawnhelper.wasm
one () { # one <where> <program name> <options and class>...
  local where=$1 name=$2 from; shift 2; rm -rf "$T/work"; mkdir "$T/work"; from=$(date +%s%N)
  bash "$R/tests/launch.sh" "$T" 300 -cp @APP@ "$@" 2>&1 | grep -aE ' ms| us|^Hello' | sed "s/^/@ $where $name | /"
  echo "@ $where $name | whole: $((($(date +%s%N) - from) / 1000000)) ms"
}
all () { # all <where>
  one $1 Hello Hello; one $1 Speed Speed; one $1 FileIo FileIo; one $1 Small Small; one $1 FileCalls FileCalls; one $1 Th Th
}
for ((n = 0; n < ROUNDS; n++)); do for where in "$@"; do
  case $where in
    desktop) LAUNCH_JAVA=$DESKTOP_JAVA/bin/java all desktop ;;
    node | tab)
      [ $where = tab ] && export LAUNCH_TAB=1 TAB_SANDBOX=1 || unset LAUNCH_TAB
      export JAVA_WASM=$DIST/java.wasm; [ "$where$n" != tab0 ] || one $where first Hello
      all $where; one $where interpreted -XX:-UseWasmJIT Speed
      [ ! -f "$DIST/java-pic.wasm" ] || { export JAVA_WASM=$DIST/java-pic.wasm; one $where pic-Hello Hello; one $where pic-Th Th; }
      unset LAUNCH_TAB ;;
  esac
done; done
