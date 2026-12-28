# What holds the memory of a Java program

Measured on the build machine (4 cores, 15 GB, Linux), headless Chromium 159 and Node 24.11.1. A number is the proportional share (PSS) of the
tab's one process, or of Node's, which counts a page once however many hold it. "Before" is the build before these changes to memory; "after" has their patches and the host's. The router is `examples/i2p` on `testnet.py`'s network, ten minutes after its start ("before", in
the tab, after 24 minutes: 1,326 MB after four). MB are 2^20 bytes.

## In a tab

| | Hello, waiting | | 100 idle threads | | The I2P router | |
|---|---|---|---|---|---|---|
| | before | after | before | after | before | after |
| Workers | 15 | 13 | 116 | 113 | 83 | 90 |
| The program's own memory | 14 | 14 | 18 | 18 | 98 | 95 |
| Files of the site, buffers | 48 | 47 | 62 | 60 | 303 | 134 |
| Heaps of the engine, one for each Worker | 45 | 30 | 224 | 144 | 232 | 152 |
| Tables of functions, one for each Worker | 11 | 4 | 96 | 21 | 85 | 33 |
| `malloc` of the browser: modules, scripts, each Worker's own | 80 | 69 | 272 | 260 | 291 | 258 |
| Compiled code | 9 | 6 | 12 | 9 | 96 | 47 |
| Stacks of the engine, the rest | 16 | 14 | 89 | 97 | 87 | 100 |
| The browser's own files | 60 | 61 | 61 | 60 | 46 | 48 |
| **All** | **282** | **245** | **835** | **669** | **1,240** | **867** |

`tests/load`: 1,951 MB before and 1,536 after at the highest, while 400 threads live; 171 and 174 once Java has ended.
The same in Node: Hello 381 and 324, 100 idle threads 1,821 and 1,145, the router after ten minutes 1,578 and 1,132.

## What each is

- **The program's memory.** 780 MB of addresses for the router, of which 88 hold something: heap 24, metaspace 16, what C allocated (made code kept as bytes
  among it) and stacks the rest. `memory.grow` never shrinks, but what is only reserved, the 512 MB of the heap first, is never touched and costs nothing: the host
  clears no page that is clear.
- **Files.** Each file was held by the page, by the program's Worker, and `java.wasm` four times. Now all share one copy (`shared-bytes.ts` of the host).
  Of what is left 67 MB are `lib/modules` and 12 `java.wasm`.
- **A Worker** of Chromium that does nothing takes 2.3 MB, the host's script 0.4, an instance of `java.wasm` 0.9: 3.6 MB that no change here takes away, a hundred
  times for a hundred threads. On top were 0.8 MB for the 48,000 reserved places of compiled methods, which a thread now gets in part and when it first
  runs one, and about 0.7 MB of garbage, which nothing collected while the thread waited. It stays: every way to
  collect it costs more than it is worth ("How a thread collects").
- **Made code.** The router's threads installed 5,867 modules, 3,479 of them different, each some 18 KB beside its code. A full block of 32 methods is now one
  module for every thread, and takes the place of the single ones a thread had once that thread waits and has taken nothing for 5 s
  (`before_wait` in `port/jit/wasmJit.cpp`): taken at once, the engine began anew with code it had made fast, and short programs ran a tenth slower.
- **How a thread collects.** It does not. An engine's last resort drops the code of the whole process that is not yet optimised, 80 times in the router's first 40 s (with a
  profiler), and each thread has it compiled again. An ordinary collection forced by four buffers of 1 GiB drops none, but Windows counts them as used: a hundred threads
  that do so at once ask for 455 GB, and with 14 GB to be had a program with 400 threads died in 4 of 6 runs. One brought on by a small buffer frees nothing that can be
  measured. `notes/short-memory` holds the tools.
- **A second compilation.** A site whose files are packed had `java.wasm` compiled twice, once with checks for signals in its loops and once without: 12 MB and the time.

## What is left, the largest first

- The page's script is 11.6 MB, held twice by the browser (21 MB): 8.3 MB of it are packed scripts for children of Node, which a site with Java alone never starts.
  They are in every bundle that can start a child. Hello would take some 16 MB less without them.
- `java.wasm` is held as bytes beside the engine's own copy (12 MB), for a program that reads or starts `bin/java`.
- Fewer threads: each is 3.6 MB at least.

## What it costs

`tests/bench`, medians of 3 rounds: operations 0.6% quicker and programs 0.4% slower once warm, the first run of a program 1.7% quicker, all within the
noise; the first run of a single operation, some microseconds, 10% slower. Hello starts as before (1.2 s in Node), as do 100 threads.

## The router on the open network

A tab of Chromium 161 on a busy server of 12 cores, hidden mode, one run each. 1,159 to 1,170 MB five minutes after the start, 1,236 after fifteen.

| At five minutes | MB | Modules of made code | Workers |
|---|---|---|---|
| As shipped | 1,170 | 3,884 | 99 |
| `-XX:WasmJITCallThreshold=1000 -XX:WasmJITLoopThreshold=5000` | 1,099 | 2,071 | 98 |
| `-XX:-UseWasmJIT` | 883 | 0 | 96 |

Java's own memory is 71 to 98 MB of it (heap 17 to 24 used), `lib/modules` 67. Made code is some 290 MB, about 75 KB for each module. An empty Worker in a
blank tab takes 2.2 MB, one with the host's script 2.8.
