#!/usr/bin/env bash
# checked.sh [<k> <n>]: the programs of run.sh and the random ones on a fastdebug Java (DEBUG_LEVEL=fastdebug DIST_JAVAFX=no scripts/dist.sh <folder>),
# whose HotSpot checks itself, under each set of options below; shard k of n. One line for each run of an area: `ok`, or `BAD` and the first words of
# what went wrong. The whole output is in $CHECKED_LOGS (default: a new folder, which is told). Exit 1 when one is bad.
# Variables as in run.sh, with JAVA_WASM and JAVA_HOME_IMAGE those of the fastdebug build. CHECKED_AREAS and CHECKED_ONLY (a part of the options) take fewer.
set -u
TESTS=$(cd "$(dirname "$0")" && pwd); k=${1:-0} n=${2:-1}
LOGS=${CHECKED_LOGS:-$(mktemp -d "${TMPDIR:-/tmp}/checked.XXXXXX")}; mkdir -p "$LOGS"; echo "logs in $LOGS"
export ORIVON_TRAP_ON_ASSERT=1 TIMEOUT_SCALE=${TIMEOUT_SCALE:-20} JOBS=${JOBS:-3}
now="-XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1"
sets=(
  ""
  "$now"
  "-XX:-UseWasmJIT"
  "-XX:+VerifyBeforeGC -XX:+VerifyAfterGC $now"
  "-XX:+ScavengeALot -XX:ScavengeALotInterval=3000"
  "-XX:+ScavengeALot -XX:ScavengeALotInterval=3000 $now"
  "-XX:+FullGCALot -XX:FullGCALotInterval=20000 $now"
  "-XX:+ScavengeALot -XX:ScavengeALotInterval=10000 -XX:+VerifyBeforeGC -XX:+VerifyAfterGC"
  "-XX:+SafepointALot -XX:GuaranteedSafepointInterval=5 $now"
  "-XX:+DeoptimizeALot $now"
  "-XX:+VerifyLastFrame $now"
  "-XX:+VerifyStack -XX:MaxJavaStackTraceDepth=50"
  "-XX:+WalkStackALot"
  "-XX:+GenerateOopMapALot"
  "-XX:+VerifyOops $now"
  "-Xcheck:jni $now"
  "-XX:+CheckJNICalls"
  "-XX:+UseParallelGC"
  "-XX:+UseParallelGC -XX:+VerifyBeforeGC -XX:+VerifyAfterGC -XX:ParallelGCThreads=3"
  "-XX:+UseG1GC"
  "-XX:+UseG1GC -XX:+VerifyBeforeGC -XX:+VerifyAfterGC -XX:+VerifyDuringGC -XX:InitiatingHeapOccupancyPercent=5"
  "-XX:+UseG1GC -XX:+ScavengeALot -XX:ScavengeALotInterval=5000 -XX:+ExplicitGCInvokesConcurrent"
  "-XX:-UseTLAB $now"
  "-Xss256k $now"
  "-Xmx64m $now"
  "-Xmx1500m $now"
  "-Xverify:all $now"
  "-XX:+StressRewriter $now"
)
read -ra areas <<< "${CHECKED_AREAS:-jit gc lang threads}"
bad=0 at=0
for o in "${sets[@]}"; do
  [[ $o == *"${CHECKED_ONLY:-}"* ]] || continue
  for area in "${areas[@]}"; do
    [ $((at++ % n)) = "$k" ] || continue
    log=$LOGS/$at.log; s=$SECONDS
    if LAUNCH_OPTIONS="-XX:+UnlockDiagnosticVMOptions -XX:+UnlockExperimentalVMOptions $o" "$TESTS/run.sh" "$area" > "$log" 2>&1; then echo "ok  $area [$o] $((SECONDS - s)) s"
    else bad=1; echo "BAD $area [$o] $((SECONDS - s)) s, $log: $(grep -a -E '^  FAIL' "$log" | sed 's/^  FAIL[^:]*: //' | tr '\n' ' ') $(grep -a -m1 -E 'assert\(|guarantee\(|Error:|Internal Error' "$log" | cut -c1-200)"; fi
  done
done
exit $bad
