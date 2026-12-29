# HotSpot with its own checks on

Node, fastdebug java.wasm c896b9c4058c, built from sources on the way to 0.1.1. A set of options without a line was not run.

| What | Answer |
|---|---|
| tests/run.sh threads | 20 of 22; Safepoints had no recorded answer, StartCost is a time limit |
| LockOncePerThreadLoops, 24 runs, 2 at once, load about 25 | 24 ended well, no assert |
| jtreg/run.py jdk/java/util/concurrent | 47 of 47 |
| tck of java.util.concurrent, eager and late | 4,099 each, no failure |
| tests/debugger/jdb.py steps, changes, traces | as desktop Java |

```
BAD gc [-XX:+WalkStackALot] 309 s: gc/HandleOverflow
BAD lang [-XX:+WalkStackALot] 63 s: lang/UnixIdentity
ok  gc [-XX:+CheckJNICalls] 45 s
BAD lang [-XX:+CheckJNICalls] 43 s: lang/UnixIdentity
ok  gc [-XX:+UseParallelGC] 53 s
ok  gc [-XX:+UseParallelGC -XX:+VerifyBeforeGC -XX:+VerifyAfterGC -XX:ParallelGCThreads=3] 69 s
BAD lang [-XX:+UseParallelGC] 47 s: lang/UnixIdentity
BAD lang [-XX:+UseParallelGC -XX:+VerifyBeforeGC -XX:+VerifyAfterGC -XX:ParallelGCThreads=3] 50 s: lang/UnixIdentity
ok  gc [-XX:+UseG1GC] 111 s
ok  gc [-XX:+UseG1GC -XX:+VerifyBeforeGC -XX:+VerifyAfterGC -XX:+VerifyDuringGC -XX:InitiatingHeapOccupancyPercent=5] 421 s
ok  gc [-XX:+UseG1GC -XX:+ScavengeALot -XX:ScavengeALotInterval=5000 -XX:+ExplicitGCInvokesConcurrent] 160 s
BAD lang [-XX:+UseG1GC] 67 s: lang/UnixIdentity
BAD lang [-XX:+UseG1GC -XX:+VerifyBeforeGC -XX:+VerifyAfterGC -XX:+VerifyDuringGC -XX:InitiatingHeapOccupancyPercent=5] 68 s: lang/UnixIdentity
BAD lang [-XX:+UseG1GC -XX:+ScavengeALot -XX:ScavengeALotInterval=5000 -XX:+ExplicitGCInvokesConcurrent] 65 s: lang/UnixIdentity
ok  gc [-Xss256k -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 495 s
BAD lang [-Xss256k -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 77 s: lang/UnixIdentity
ok  gc [-Xmx64m -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 530 s
BAD lang [-Xmx64m -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 93 s: lang/UnixIdentity
ok  lang [-Xmx1500m -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 87 s
ok  lang [-XX:+GenerateOopMapALot] 141 s
ok  lang [-XX:+VerifyOops -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 94 s
ok  lang [-Xcheck:jni -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 96 s
ok  lang [-XX:-UseTLAB -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 96 s
ok  lang [-Xverify:all -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 108 s
ok  lang [-XX:+StressRewriter -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 113 s
ok  threads [-XX:+UseG1GC -XX:+VerifyBeforeGC -XX:+VerifyAfterGC -XX:+VerifyDuringGC -XX:InitiatingHeapOccupancyPercent=5] 1370 s
ok  threads [-XX:+ScavengeALot -XX:ScavengeALotInterval=3000 -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 898 s
BAD threads [-XX:+SafepointALot -XX:GuaranteedSafepointInterval=5 -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 1189 s: threads/StartCost
ok  threads [-XX:+UseParallelGC -XX:+VerifyBeforeGC -XX:+VerifyAfterGC -XX:ParallelGCThreads=3] 1129 s
BAD threads [-Xss256k -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 1167 s: threads/DeepLocks threads/Safepoints threads/VirtualEdges
BAD threads [-Xmx64m -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 1213 s: threads/Safepoints threads/StartCost
BAD threads [-XX:+CheckJNICalls] 852 s: threads/Deadlock threads/HoldThreads
BAD jit [-XX:+UseG1GC -XX:+VerifyBeforeGC -XX:+VerifyAfterGC -XX:+VerifyDuringGC -XX:InitiatingHeapOccupancyPercent=5] 428 s: jit/Answers jit/Options jit/SwappedUnder
BAD jit [-XX:+UseParallelGC -XX:+VerifyBeforeGC -XX:+VerifyAfterGC -XX:ParallelGCThreads=3] 748 s: jit/Answers jit/Options       ! src/hotspot/share/oops/instan
BAD jit [-Xss256k -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 333 s: jit/Answers jit/Deep jit/DeepLocks jit/FirstDeep jit/FirstUseDeepDown jit/GoesRound jit/Rare
BAD jit [-Xmx64m -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 338 s: jit/Answers       ! src/hotspot/share/oops/instanceKlass.hpp:924: assert(k->is_instance_kl
BAD jit [-XX:+VerifyOops -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 318 s: jit/Answers       ! src/hotspot/share/oops/instanceKlass.hpp:924: assert(k->is
BAD jit [-XX:-UseTLAB -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 285 s: jit/Answers       ! src/hotspot/share/oops/instanceKlass.hpp:924: assert(k->is_insta
BAD jit [-XX:+StressRewriter -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 350 s: jit/Answers       ! src/hotspot/share/oops/instanceKlass.hpp:924: asse
ok  gc [-Xmx1500m -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 55 s
ok  gc [-XX:+GenerateOopMapALot] 84 s
ok  gc [-XX:+VerifyOops -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 56 s
ok  gc [-Xcheck:jni -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 59 s
ok  gc [-XX:-UseTLAB -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 56 s
ok  gc [-Xverify:all -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 68 s
ok  gc [-XX:+StressRewriter -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1] 63 s
BAD lang [-XX:+VerifyStack -XX:MaxJavaStackTraceDepth=50] 184 s: lang/StackOverflow
```
