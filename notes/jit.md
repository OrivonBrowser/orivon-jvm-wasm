# The compiler of hot methods: what it does, what it costs, how to look into it

`port/jit/wasmJit.cpp` turns the bytecode of a method called 200 times, or of a loop that went round 1,000 times, into one WebAssembly
function. It comes from browser-jvm; ideas for what is quicker here come from WjASM's `docs/jit.md`. `patches/openjdk/0300-*` is its part in OpenJDK.

- **A call** goes from compiled code straight to compiled code: `Method::_wasm_call` is a slot of the thread's function table. A slot holds
  `install_and_run` until the thread has the code. A thread that comes late takes up to 32 methods in one module. The modules of one method a thread
  took as it compiled are replaced by their block's when it waits (`before_wait`, `notes/memory.md`).
- **A frame** is an interpreter's frame, of which compiled code writes four words; `ready()` completes it before the VM may look at it.
  Whatever a C++ helper does that may get to a safepoint, throw, or make a frame has to call `ready()` first (`VM_CALL` does).
- **The table** has 48,000 places. A thread fills the first 8,192 when it first runs compiled code (about 1 ms) and the others if it gets there. When all
  are used, what is new is interpreted. The place of a method that is gone is not used again.
- **A redefined class** (an agent, a debugger) ends all compiled code for good: everything is interpreted from then on.
- **Natives** that need no frame (`hashCode`, `Class.isInstance`, `clone`, `Reference.get`, `nanoTime`...) are answered from the caller's stack.
- **Barriers**: WebAssembly has the full one only, 20 ns on x86, where most of the VM's need none. The VM finds out which processor it is on from the
  sign of 0/0 and leaves them out on x86. On others compiled code also has one after `new` and at the end of a constructor.
  **No run on ARM was made**: a tab on a phone should run `tests/run.sh threads` and `fuzz` before anyone relies on it.

## Deep recursion

An engine's stack holds some 700 to 1,500 Java calls, a desktop's thread 4,000 to 20,000. When it is used up, `ZeroStack::run_elsewhere` runs the next call as
a context of its own (`ucontext.h`, WebAssembly's stack switching), and the limit is the thread's memory (`-Xss`). Calls before a `StackOverflowError` with `-Xss1m`,
the same in Node 24 and in Chromium 159 (`tests/jit/Deep.java` holds a floor under them):

| | desktop, interpreted | here | here before |
|---|---|---|---|
| a small static method | 9,077 | 12,303 | 1,700 |
| synchronized | 7,866 | 11,233 | 1,507 |
| through a lambda | 4,538 | 6,151 | 850 |
| reflection | 1,082 | 1,565 | 210 |
| a round of `(a\|b)*` | 1,202 | 1,768 | 244 |

Where the host cannot switch (below a call that came from JavaScript), the engine's stack stays the limit and the error is the ordinary one.

## Looking into it

`-XX:-UseWasmJIT` interprets everything. `-XX:+PrintWasmJIT` prints each method that is compiled, or why it is not, names the functions for a profiler, and tells
what compiled code still leaves to the interpreter or to natives, each time a count doubles from 1,024. `-XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1` compiles
everything at once. `LAUNCH_OPTIONS` gives such options to `tests/run.sh`, `FUZZ_PROPS` to `tests/fuzz/fuzz.sh`.
V8's own profiler sees compiled methods by name: `NODE_FLAGS="--prof --logfile-per-isolate" tests/java.sh -XX:+PrintWasmJIT ...`.

## Numbers

`tests/bench/run.js`, 16 programs, warm, medians of 3 rounds on a shared 4-core machine (noise up to 40%): 1/16 of the interpreter's time in the geometric mean, and
3.9 times desktop C1's. `gzip` (zlib, in C) and `threads` (a new Worker for each thread, 15 to 26 ms) are not the compiler's: they take what the interpreter takes.
What the host adds to an atomic so that it follows memory another thread grew was measured by leaving it out: nothing in the operations with
atomics, 0 to 4% in the programs, within the noise. Taking all memory at the start would not pay.
