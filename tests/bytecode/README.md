# Every bytecode, every type, every edge

`port/jit/wasmJit.cpp` turns bytecode into WebAssembly while a program runs. The programs javac makes hold only part of what a class file may
hold, so `Gen.java` writes class files itself (`java.lang.classfile`), from one table of cases, and `run.py` runs each case on ours in many
ways. No expected answer is written down: desktop Java's interpreter gives each one in the same run.

```bash
tests/bytecode/run.py                                      # all, some 7,300 cases; the variables are those of tests/run.sh
LAUNCH_TAB=1 tests/bytecode/run.py --shard 2/10            # a tenth of them, in a tab of Orivon
tests/bytecode/run.py --families flow,knot --seeds 1-5000  # random control flow, more of it
tests/bytecode/run.py --ways eager,gc --families call,var
```

A case is one method body, the arguments it is tried with, and the classes it needs. It stands in its class three times: `body`; `caller`,
which calls it with a value of its own below the arguments (small bodies are copied into it); and `loop`, where it is the body of a loop, so
that code entered in the middle of the loop has it and what it throws is caught there. Compared is what `rt/Sink.java` makes of each call:
the result to the bit, or the exception's class, message (the helpful words for null too), causes, and stack trace with a line for each
instruction; and the fields and calls (`rt/S.java`) from before the throw.

A case counts as tried in a way only if `-XX:+PrintWasmJIT` said that its method was compiled. The others are in `left.txt` of `--out`, each
with the compiler's reason. `Opcodes.java` says which of the JVM's 213 instruction forms the cases hold: all of them.

## The cases

| Family | What | Cases |
|---|---|---|
| `arith`, `arithc` | each operator and conversion of int, long, float and double, on all pairs of 16 to 24 edge values (0, -0.0, MIN, MAX, 2^31, 2^53 + 1, subnormals, infinities, NaN with sign and payload, shift counts over the width); `arithc`: one side a constant | 2,089 |
| `branch` | each `if`, forward, backward and over nothing, on edges, on constants, and on the result of `lcmp`, `fcmpl/g`, `dcmpl/g` | 216 |
| `const`, `condy` | each constant instruction; `ldc`, `ldc_w`, `ldc2_w` of every kind of constant with the bits of NaNs; classes, method types and all 9 kinds of handle, also those that cannot be resolved; dynamic constants of every type, whose method throws, gives null, gives the wrong type, or needs itself | 229 |
| `local` | each load, store and `iinc` in its short, plain and `wide` form, places 0 to 65,534; one place used for one type after another and halves of a long written over; 30 to 400 locals in use at once (the compiler keeps 64) | 316 |
| `stack` | every form of `pop*`, `dup*` and `swap` with each combination of types, of arguments, constants and results of calls | 699 |
| `array`, `copy` | each array load and store for each element type (`baload` on bytes and booleans), index -1, 0, length - 1, length, MIN, MAX, null arrays; `newarray` around the 512 bytes up to which code makes arrays itself; `multianewarray` with fewer lengths than the type has, 255 of them, negative ones; `ArrayStoreException`; `System.arraycopy` | 249 |
| `field`, `fieldx` | get and put, static or not, volatile or not, of each type, with values that need cutting; the wrong kind of field, none, private, final, a class whose start fails | 73 |
| `cast` | `checkcast` and `instanceof` of 21 types on 13 kinds of object; classes that are first looked up when code is there | 131 |
| `monitor` | enter and exit in 22 orders, also not in pairs; synchronized methods; 40 locks held | 47 |
| `intrinsic`, `object` | methods the compiler writes itself, on edges | 69 |
| `switch` | `tableswitch` from MIN and to MAX, of 1 to 1,900 cases; `lookupswitch` of 0 to 2,000, dense, sparse, both; jumping back | 156 |
| `loop` | entered at two places, with one head, within one another, a jump back with values on the stack, code after a loop without end | 45 |
| `jsr` | subroutines of class files of versions 45 to 49: `jsr`, `jsr_w`, `ret`, `wide ret`, nested, in loops, with loops, left by `goto` | 60 |
| `handler` | that covers itself, begins inside its range, is fallen into; several that fit; one whose class is missing | 8 |
| `throw` | an exception at each instruction that can throw one, with values in locals and on the stack: caught there, not caught, and three small methods deep | 210 |
| `size`, `deep` | code of 7,990 to 65,535 bytes, 100 to 1,501 blocks in four shapes, 255 slots of arguments, 65,000 locals, a stack 2,500 deep; a method of 1,490 blocks that is compiled when the stack is nearly used up | 93 |
| `call` | each invoke on each kind of target: final, private, static, abstract, default, two defaults that clash, missing, of the wrong kind, on null, on a class that is not started, or fails to; one constant for `invokevirtual` and `invokespecial` | 137 |
| `site` | 1, 2, 3, 4, 5 and 50 classes at one call, each first met after the code was made | 48 |
| `over` | the stack runs over at each kind of call, objects among its arguments, while collections come | 11 |
| `result` | arguments and results of each type through each kind of call, handles and reflection; an int where a byte, short, char or boolean is declared | 63 |
| `handle`, `var`, `indy` | `invokeExact` and `invoke` with right and wrong types and null; all 31 modes of a `VarHandle` on fields, arrays, byte arrays and direct buffers of each type; `invokedynamic` whose method fails; call sites that are given another target | 1,954 |
| `flow`, `knot` | random control flow, `--seeds`: 2 to 41 blocks with a stack of their own on entry, a local that changes its type, shuffles of the stack, calls, locks, handlers; in `knot` a loop may be entered anywhere | 400 |

## The ways

| Way | |
|---|---|
| `off` | the interpreter alone |
| `eager` | compiled at the first call, when nothing is resolved |
| `osr` | only entered in the middle of a loop |
| `late`, `noinline` | called until hot, copied into the caller where it fits, and never copied |
| `hot` | the thresholds as shipped |
| `gc` | a collection every few allocations, and a thread that calls `System.gc()` all the time |
| `again` | compiled anew as soon as code met something that was not resolved |
| `threads` | 8 threads at once in the same classes |

What the compiler leaves to the interpreter for good, and so is only right there: code over 8,000 bytes, over 1,500 blocks, a loop with two
entries (`irreducible`), `ret`.

`known.txt` names the faults that are written down and not mended: their cases stay red, and are counted and not told.

## Last whole run

On java.wasm e61126d8cbd8, in Node, seeds 1-300, 7,303 cases, against desktop Java -Xint of the same run:

| Way | Answers | The same |
|---|---|---|
| `noinline` | 21,677 | 21,677 |
| `again` | 21,677 | 21,677 |
| `hot` | 21,677 | 21,677 |
| `threads` | 21,677 | 21,677 |
| `gc` | 21,677 | 21,677 |
| `off` | 21,677 | 21,677 |
| `eager` | 21,677 | 21,677 |
| `late` | 21,677 | 21,677 |
| `osr` (the loop form alone) | 7,074 | 7,074 |

In a tab of Orivon with Chromium's sandbox, the same build and cases:

| Way | Answers | The same |
|---|---|---|
| `hot` | 21,677 | 21,677 |
| `eager` | 21,677 | 21,677 |
| `threads` | 21,677 | 21,677 |
| `gc` | 21,677 | 21,677 |
| `late` | 21,677 | 21,677 |
| `off` | 21,677 | 21,677 |
| `osr` | 7,074 | 7,074 |
| `noinline` | 21,677 | 21,677 |

The random programs of `tests/fuzz`, seeds 1-500, on the same build in Node: 498 programs (javac 27.0.1.1 itself fails on seeds 136 and 159),
74,682 answers in six sets of options, all desktop Java's.

In a tab, seeds 1-200: 198 programs, 29,664 answers, all desktop Java's.

All 7,303 cases in one process (`--batch 8000 --ways eager`, in Node): 21,677 answers, all the same, no module refused.

Random flow graphs, `--families flow,knot --seeds 301-5000`, in Node: 6,266 cases; `eager`, `late`, `gc` 18,798 answers each and `osr` 6,266, all the same.
