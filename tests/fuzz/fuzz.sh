#!/usr/bin/env bash
# Random Java programs on desktop Java and on any other Java started by a command: the answers must be the same
# (FuzzRun.java). From WjASM's jit/test (MIT, see LICENSE beside this file).
#   FUZZ_CMD='command before java arguments, {dir} = folder of classes' [FUZZ_CP=path] fuzz.sh [count | seed... | from-to...]
# Default: seeds 1 to 12. A count also runs the program 0 (F0.java). Without FUZZ_CMD the engine is desktop Java
# itself, which checks this test and nothing else.
# Exit: 0 the same, 1 different (seed, method and first differing round are printed), 2 could not run.
#   FUZZ_CONFIGS="inline late"  only these sets of options (FuzzRun.CONFIGS)        FUZZ_PROPS  more options for the engine
#   FUZZ_ONLY="lock alloc"      more of these kinds         FUZZ_REDUCE=300  make each failing program small
#   FUZZ_SHOW=4 FUZZ_SELFTEST=1 FUZZ_STRICT=1 FUZZ_JOBS=3 FUZZ_BATCH=12 FUZZ_TIMEOUT=240 FUZZ_HOST_TIMEOUT=120 FUZZ_BUILD
set -uo pipefail
S="$(cd "$(dirname "$0")" && pwd)"
JDK="${JDK:-${DESKTOP_JAVA:?set JDK or DESKTOP_JAVA}}"
B="${FUZZ_BUILD:-${TMPDIR:-/tmp}/jit-fuzz}"
export LC_ALL=C.UTF-8
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS
mkdir -p "$B/rt" "$B/tool" && B="$(cd "$B" && pwd)" || exit 2
exec 9> "$B/lock"; flock 9  # one run at a time in a build directory
rm -rf "${B:?}"/cand* "${B:?}"/run*.out* "${B:?}"/rt/*
"$JDK/bin/javac" -encoding UTF-8 -d "$B/tool" "$S/FuzzGen.java" "$S/FuzzRun.java" || exit 2
"$JDK/bin/javac" -encoding UTF-8 -g -nowarn -XDsuppressNotes -Xlint:none -d "$B/rt" "$S/Rt.java" "$S/F0.java" "$S/F0First.java" "$S/Snap.java" || exit 2
# Every answer is right too where nothing gets compiled, and then this tests the interpreter alone.
if [ -n "${FUZZ_CMD:-}" ]; then
  told=$(${FUZZ_CMD//\{dir\}/$B/rt} -XX:+IgnoreUnrecognizedVMOptions -XX:+PrintWasmJIT -XX:WasmJITCallThreshold=1 -version 2>&1 < /dev/null | grep -a '^wasm jit: .* bytecodes, ')
  made=$(grep -a -c ' bytecodes, [1-9][0-9]* bytes, ' <<< "$told"); refused=$(grep -a -v ' bytecodes, [1-9][0-9]* bytes, ' <<< "$told" | grep -a -c .)
  if [ -n "$told" ]; then echo "java -version compiles $made methods, and $refused not"; [ "$made" -gt $((refused * 20)) ] || { echo "the compiler does not work" >&2; exit 2; }; fi
fi
# Desktop Java as the engine gets the options FuzzRun.host gives the desktop Java it is held to, or last bits of Math and some stack traces differ.
[ -n "${FUZZ_CMD:-}" ] || export FUZZ_PROPS="-XX:-OmitStackTraceInFastThrow -XX:+UnlockDiagnosticVMOptions -XX:+IgnoreUnrecognizedVMOptions -XX:-UseLibmIntrinsic -XX:DisableIntrinsic=_dsin,_dcos,_dtan,_dlog,_dlog10,_dexp,_dpow,_dsinh,_dtanh,_dcbrt,_arraycopy ${FUZZ_PROPS:-}"
exec env FUZZ_CMD="${FUZZ_CMD:-$JDK/bin/java}" "$JDK/bin/java" ${TMPDIR:+-Djava.io.tmpdir="$TMPDIR"} -XX:ErrorFile="${TMPDIR:-/tmp}/jit-fuzz-hs_err_%p.log" -Dfuzz.build="$B" -cp "$B/tool" FuzzRun "$@"
