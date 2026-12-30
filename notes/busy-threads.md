# What Java asks of the machine beside threads that compute

A few calls of the host return only when every running thread of the program has made a call of the host too: a library that is loaded, a
symbol looked up for the first time, slots of the function table, a function made for a callback. Java that computes makes none by itself.
So `HostWait` (`port/jit/wasmJitHost.hpp`) has a thread look at the host at each poll it disarms, and a poll is armed every 20 ms.

`tests/busy/Calls` asks 67 things beside four threads that only compute, `tests/busy/Loads` 11 of libraries, `tests/jni/JnaBusy` JNA's own
look-ups and callbacks. All come back in Node, compiled and with `-XX:-UseWasmJIT`, and in a tab with the sandbox (JnaBusy: compiled only).
Milliseconds of one run in Node on a busy 4-core machine:

| Asked | Before | Now |
|---|---|---|
| a library's function looked up for the first time | never | 0.3; 9.5 for a library linked without `scripts/jni-lib.sh` |
| a function made for C to call | never | 110 |
| 30 of them, each made, called and freed | never | 330 |
| a call of C of a type not called before | never, before patch 1500 | under 35 |
| a signal sent to the program itself | never in that build | 20 to 80 |
| memory (128 MB), a program run, `System.exit`, a child ended by a signal | came back | the same |

Beside a thread that computes in C, which has no poll:

| At once | Held up until C returns |
|---|---|
| a thread, a collection, direct memory, a program run, stack traces, a signal, a call of C of a new type, a function of a loaded library looked up, `System.exit` | a library loaded, a function made for C to call, a look-up in a library linked without `scripts/jni-lib.sh` |
