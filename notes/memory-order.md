# What x86 orders by itself and ARM does not

WebAssembly's memory model has two kinds of access: atomic ones, which are sequentially consistent, and plain ones, which order nothing. V8 on ARM (read in
V8 of Node 24.11, both compilers) makes `ldar` of an atomic load, `stlr` of a store, `casal`, `swpal`, `ldaddal` of the others (`ldaxr`/`stlxr` where the processor
has no LSE), `dmb ish` of `atomic.fence`, and `ldr` and `str` of plain ones. On x86 only the fence and the atomic store and exchanges cost anything.

**Which processor it is.** `vm_version_zero.cpp` divides 0 by 0: x86 gives a negative NaN, ARM a positive one. The operands are `volatile`, so clang leaves the division and V8 cannot
know them as it compiles; `f64.div` is one `fdiv` in both compilers. Where an engine worked it out itself it would give its own, positive NaN: an x86 taken for ARM is slower, never wrong. `java -Xlog:os=info -version` says the answer.

**The rule.** `OrderAccess::loadload`, `storestore`, `loadstore`, `acquire`, `release` are a full fence where `wasm_orders_weakly`, and hold back only clang on x86. `load_acquire` and `release_store` are the atomic load and store. Every place of HotSpot
that uses them is right on both. What goes wrong is a place that uses none: the table has those of the parts that are ours, or that HotSpot writes for other processors under a name that is not ours.

| Place | Order wanted | What there is where memory is ordered weakly | Enough on ARM? |
|---|---|---|---|
| `JavaThread::set_thread_state`, `thread_state` | release, acquire | a load-acquire and a store-release (patch 1400; HotSpot has them for PPC64, AARCH64, RISCV64 by name) | yes; plain ones were not: `transition_from_java` into a native has nothing else |
| the same, from the VM into blocked or native | release | `storestore` before it | yes |
| the same, out of a native or a wait | store before the poll's load | `set_thread_state_fence` | yes |
| `SafepointSynchronize::arm_safepoint`, `block`, `disarm_safepoint` | state before polls; states after polls | fences and `storestore` of its own | yes |
| the quick forms of getfield, putfield, `invokevfinal` in the interpreter | the entry after the bytecode | the quick form waits for the mark, a load-acquire (patch 1400) | yes; the branch before it orders no loads |
| their slow forms, `invokedynamic`, `invokehandle` | the entry after its mark | `is_resolved`, an acquire | yes |
| `_fast_aldc` | none | null is looked for; what is behind the reference depends on it | yes |
| `native_entry`: the handler, then the native's address | the address after the handler | a fence between them (patch 1400) | yes; without it an `UnsatisfiedLinkError` that is none |
| `new` and arrays in compiled code, `jit_new`, `native_clone`, `native_allocate` | the head before the reference | fence, `storestore` | yes |
| the end of a constructor: interpreted, or called | the fields before the reference | `storestore`, fence in `return_value` | yes |
| the end of a constructor copied into its caller | the same | a fence where the copied code ends (`inline_return`) | yes |
| volatile fields and `Unsafe` in compiled code | sequentially consistent | atomic accesses | yes |
| `Unsafe`'s fences in compiled code | as named | a full fence | yes |
| `see_class`: the class, then the count of unloads | release, acquire | a store-release, a load-acquire (patch 1200) | yes; plain: the count of now with a class of before, maybe gone |
| `Method::_wasm_call` | after the entry it leads to | a release before it (patch 1400), and `install` looks whether the entry is seen | yes |
| `WasmEntry`: `next`, `bytes`, `index` | release, acquire | `release_store`, `load_acquire`; `install` reads under the lock | yes; three plain reads of `index` made acquires |
| `WasmEntry::frame_words` | after `index` | read plain after a plain `index` | a 0 makes the call go round once more, no harm |
| `entries`, `free_bits`, `ripe` | the lock's | under the lock, or at a safepoint | yes |
| `released`, `released_count` | release, acquire | so | yes |
| `WasmCallCache::targets` | both halves at once | one aligned 64-bit access | yes |
| the poll word: `arm_local_poll`, the ticker | seen some time | plain | yes: arming orders by `arm_safepoint`'s fence; the helper takes an acquire |
| the ticker's `ticks`, the counts of calls and rounds | none | plain | yes |
| frames written late (`ready`, `finish_frames`) | before the state that lets others look | the thread's own writes, then the state | as good as the state's order: the first row |
| `last_Java_frame`, `top_zero_frame`, the lock stack | the same | the same | the same |
| locks: `quick_enter`, `monitorexit` | acquire, release | an exchange, with a full fence behind it | yes |
| the C library: `dlmalloc`'s lock, `pthread_mutex` | acquire, release | exchanges, an atomic store | yes |
| `LinuxWaitBarrier::wait` | acquire | none after the futex, but `block` has a `loadstore`, which is a full fence here | yes |

`Unexpected message from frame manager` with a frame of no kind: the message (`istate->_msg`) and the frame's kind are written by the frame's own thread alone (`InterpreterFrame::build`, `finish_method`, `finish_frames`,
`jit_finish_call`, `main_loop`), so two threads cannot race for them. What else writes into that memory is a collector, which moves references in the frames it finds: with the anchor of an earlier call it finds frames that are gone.

A processor without LSE has one more: V8 then makes `ldaxr`/`stlxr`, behind which a later plain access may come first. HotSpot's fence behind each exchange (`TRAILING_MEM_BARRIER`) covers the VM; compiled code needs none, since Java orders only volatile ones, and `ldar` stays behind `stlxr`.

**`-XX:+UnlockDiagnosticVMOptions -XX:+WasmWeakMemory`** makes x86 order what ARM needs, to test that the ways of the table are taken; it cannot show that they are enough. `tests/order/ask.sh` deals the trials of `tests/order/ASK` out to machines with another processor.

None of this has been seen to work on ARM yet: it was read in the sources, and run on x86, which shows none of these faults.

On x86 the mends cost nothing that can be measured: nine programs of `tests/bench`, six rounds on a quiet machine, medians: compiled 1.007 of the time before, where the same build against itself gave 0.990; interpreted 1.004 against 1.011.
