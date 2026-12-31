# The compiler of hot methods: what it does, what it costs, how to look into it

`port/jit/wasmJit.cpp` turns the bytecode of a method called 200 times, or of a loop that went round 1,000 times, into one WebAssembly
function. It comes from browser-jvm; ideas for what is quicker here come from WjASM's `docs/jit.md`. `patches/openjdk/0300-*` is its part in OpenJDK.

- **A call** goes from compiled code straight to compiled code: `Method::_wasm_call` is a slot of the thread's function table. A slot holds
  `install_and_run` until the thread has the code. A thread that comes late takes up to 32 methods in one module. The modules of one method a thread
  took as it compiled are replaced by their block's when it waits (`before_wait`, `notes/memory.md`).
- **A frame** is an interpreter's frame, of which compiled code writes four words; `ready()` completes it before the VM may look at it.
  Whatever a C++ helper does that may get to a safepoint, throw, or make a frame has to call `ready()` first (`VM_CALL` does).
- **The interpreter's own function is not below compiled code.** It returns to the frame manager (`ZeroInterpreter::main_loop`) before a call and before a compiled loop
  begins (message `compiled_loop`), so that a recursion takes compiled code's own frames only.
- **The table** has 48,000 places. A thread fills the first 8,192 when it first runs compiled code (about 1 ms) and the others if it gets there. When all
  are used by methods that are still there, what is new is interpreted, a warning says so once, and it is compiled when some have gone.
- **A place is used again** after its method was unloaded, or compiled anew. Each thread has the old code in its own table, where nobody else can write. So
  `release_slot` notes the place in a list; every thread puts `install_and_run` back into what is new in it before it runs Java again after a safepoint
  (`WasmJit::after_safepoint`, called where a thread disarms its poll, which a safepoint arms for all, those that sleep or are in a native included); and
  `take_slot` gives a place out only when a whole safepoint has passed since. No thread is at a safepoint between reading a place's number and calling it.
  A frame that still runs the old code needs no place: the engine keeps the function for it, and drops the module after the last frame and place.
- **A method is compiled again** when its code met something not resolved 50 times. From the fourth time on the price doubles, so that a method with many
  ways through it gets good code for each, and one that never settles costs some 25 compilations in all.
- **`WasmEntry::index` is read once**, with acquire, and that number is what is tested and called. Another thread may write a new place or -1 at any moment that does not hold the lock.
- **"Not now" is never "never".** `not_now` (no room on the engine's stack, no place, a debugger there), `install_gone` (compiled again by another thread meanwhile) and
  `install_no_room` (the engine has no memory: this thread interprets for a second) leave the method as it was.
- **A program that is nearly full** is not ended by the compiler, nor made fuller. Before each method, and before a module of more than one, `memory_left` asks for 4 MB in one piece and gives it
  back: where that is not there nothing is compiled for a tenth of a second. The most seen was 3.4 MB for a method (`tests/jit/ManyLocals`), 3.7 MB for a module of 32 large ones, and 0.2 MB for
  most. Others may take the memory in between. Then a list that cannot grow notes it (`lists_short`) and gives zeros, and the compilation is thrown away at the next `failed()`: before anything
  is read past a list by its bare address, and before a loop that zeros would keep going. `tests/jit/HotWhileFull`.
- **A redefined class** (an agent, a debugger) ends all compiled code for good: everything is interpreted from then on. Code that is running at that moment has methods copied
  into it and the addresses of others, which HotSpot frees. So whatever it calls that may get to a safepoint says so in its answer (`call_result`, `allocated`), and the
  code goes on in the interpreter from there. A new helper that can reach a safepoint has to do the same.
- **A small method is copied into its caller** (up to 70 bytes, six deep, 160 bytecodes a call), one that catches exceptions too: where anything is thrown or not resolved the copy is
  left before it changed anything, and the ordinary call begins again, handler and all. So each access of a `ByteBuffer`, whose methods have a `try` around them, is part of the loop.
- **An access by a VarHandle** calls a guard, which calls what its handle's form names. The interpreter notes that method for each place (`WasmJit::see_access`, patch 1602), and the
  guard and the method are copied together, 12 deep and 400 bytecodes at most, behind a comparison with what the handle at hand has. A `MemorySegment` goes the same way. One place that
  sees several kinds of handle or segment keeps the copy of one, and the others take the calls. `tests/bench/run.js --group memory`; the time of compiling grew by less than a tenth.
  A call that converts (an int for the handle of a long, an `Object` out of it) is not copied: the guard goes by `asType` there and never reaches the method noted
  (`is_direct_access`). A copy would hold an i32 where an i64 belongs. `tests/jit/ConvertedAccess`, `CopiedCalls`.
- **Code that the engine refuses** is compiled once more with no method copied into it, and given up after that. The engine refuses a whole module for one wrong type, on a way that
  is never taken too, and the program goes on interpreted with right answers. So `tests/run.sh` fails a program of which any module was refused, in Node and in a tab.
- **Collectors**: serial, parallel (the same card mark) and G1. With any other one nothing is compiled, and a warning says so.
- **Locks and the engine's stack**: `ZeroStack::limit` says how far the engine's stack is known to reach. Only a call takes of that; a monitor or an entry frame asks
  `available_words`, the thread's memory.
- **Natives** that need no frame (`hashCode`, `Class.isInstance`, `clone`, `Reference.get`, `nanoTime`...) are answered from the caller's stack.
- **Barriers**: WebAssembly has the full one only, 20 ns on x86, where most of the VM's need none. The VM finds out which processor it is on from the
  sign of 0/0 and leaves them out on x86. On others compiled code also has one after `new` and at the end of a constructor, called or copied. `notes/memory-order.md` has every place
  that needs an order, and how to test it.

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
