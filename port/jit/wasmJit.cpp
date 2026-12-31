/*
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation. The project designates this
 * file as subject to the "Classpath" exception as provided in the LICENSE
 * file that accompanied this code.
 */

// Bytecode to WebAssembly. See wasmJit.hpp for how compiled code and the
// interpreter work together.

#include "wasmJit.hpp"

#if INCLUDE_G1GC
#include "gc/g1/g1BarrierSet.inline.hpp"
#include "gc/g1/g1ThreadLocalData.hpp"
#endif
#include "gc/shared/barrierSet.hpp"
#include "gc/shared/cardTable.hpp"
#include "gc/shared/cardTableBarrierSet.inline.hpp"
#include "gc/shared/threadLocalAllocBuffer.inline.hpp"
#include "classfile/classLoaderData.inline.hpp"
#include "classfile/javaClasses.inline.hpp"
#include "classfile/symbolTable.hpp"
#include "interpreter/bytecodes.hpp"
#include "interpreter/interpreter.hpp"
#include "interpreter/interpreterRuntime.hpp"
#include "memory/universe.hpp"
#include "oops/constantPool.inline.hpp"
#include "oops/cpCache.inline.hpp"
#include "oops/instanceKlass.inline.hpp"
#include "oops/klass.inline.hpp"
#include "oops/klassVtable.hpp"
#include "oops/method.inline.hpp"
#include "oops/objArrayKlass.hpp"
#include "oops/objArrayOop.hpp"
#include "oops/oop.inline.hpp"
#include "oops/resolvedFieldEntry.hpp"
#include "oops/resolvedIndyEntry.hpp"
#include "oops/resolvedMethodEntry.hpp"
#include "oops/typeArrayOop.hpp"
#include "prims/jvmtiExport.hpp"
#include "runtime/fieldDescriptor.inline.hpp"
#include "runtime/frame.inline.hpp"
#include "runtime/globals_extension.hpp"
#include "runtime/interfaceSupport.inline.hpp"
#include "runtime/javaThread.inline.hpp"
#include "runtime/safepoint.hpp"
#include "runtime/safepointMechanism.inline.hpp"
#include "runtime/task.hpp"
#include "runtime/signature.hpp"
#include "runtime/threadSMR.inline.hpp"
#include "runtime/vm_version.hpp"
#include "stack_zero.inline.hpp"
#include "utilities/copy.hpp"
#include "utilities/bytes.hpp"
#include "utilities/ostream.hpp"
#include "wasmJitHost.hpp"

#include <math.h>
#include <pthread.h>
#include <stdlib.h>
#include <string.h>

typedef unsigned char byte_t;

// ---- the tables -----------------------------------------------------------

// Every thread has a function table of its own. Compiled code has the same slots
// in all of them, from `table_start` on. A slot holds install_and_run until the
// thread installs the code. The table is also how the code calls the functions
// here, whose addresses are their slots. See wasmJitHost.hpp.

// ---- what compiled code calls ---------------------------------------------

// An entry's bci is that of a loop, or 0 for the method. A loop at the first bytecode has
// a number of its own, which no bytecode has.
static const int loop_at_0 = 64 * K - 1;
static inline int place_of(int bci) { return bci == loop_at_0 ? 0 : bci; }

// A loop's code: runs in the interpreter's frame. Gives a WasmJit::Result.
typedef int (*CompiledLoop)(interpreterState istate, int bci);

// How compiled code calls a method: the method's own code, or jit_call_any and
// others below. The arguments are on the caller's expression stack, and the
// result takes their place. Of the caller's state only its stack and its thread
// are looked at. Gives 0, or another number for a caller that may not just go on:
// there is a pending exception, or see changed below.
typedef int (*CompiledCall)(interpreterState caller, Method* callee);

// What a call gives that may have got to a safepoint. When a class has been given
// other methods, compiled code that is running has some of the old ones copied into
// it. So each frame of it that is come back to goes on in the interpreter.
enum { pending = 1, changed = 2 };
static inline int call_result(JavaThread* thread) {
  return thread->has_pending_exception() ? pending : JvmtiExport::has_redefined_a_class() ? changed : 0;
}

// ---- frames ----------------------------------------------------------------

// Compiled code writes of a frame only what the frame's own code does not know,
// and what ties it to the others. Whoever may get to the VM, or makes a frame of
// another kind, calls ready() first, which writes the rest, for the frame on top
// and all below it that have not had it yet. The type says so until then.
struct FrameType : ZeroFrame {
  enum {
    interpreter = INTERPRETER_FRAME,
    unfinished = 0x40,
    has_all = 0x80,      // it needs another type and no more
    padding_shift = 8    // words between the state and its stack, or its monitors
  };
  static intptr_t& of(ZeroFrame* frame) { return ((intptr_t*) frame)[-1]; }
};

static void finish_frames(ZeroFrame* frame) {
  for (; frame != nullptr && (FrameType::of(frame) & FrameType::unfinished) != 0; frame = frame->next()) {
    intptr_t type = FrameType::of(frame);
    FrameType::of(frame) = FrameType::interpreter;
    if ((type & FrameType::has_all) != 0) continue;
    interpreterState istate = (interpreterState) ((address) frame - wordSize - sizeof(BytecodeInterpreter));
    Method* method = istate->method();
    intptr_t* base = (intptr_t*) istate - (type >> FrameType::padding_shift);
    istate->set_locals((intptr_t*) frame + method->max_locals());
    istate->set_mirror(method->method_holder()->java_mirror());
    istate->set_self_link(istate);
    istate->set_oop_temp(nullptr);
    istate->set_monitor_base((BasicObjectLock*) base);
    istate->set_stack_base(base);
    istate->set_stack_limit(base - method->max_stack() - 1);
  }
}

// Compiled code does not say either where the stack ends.
static inline void ready(JavaThread* thread) {
  ZeroFrame* frame = thread->top_zero_frame();
  if (FrameType::of(frame) != FrameType::interpreter) {
    if ((FrameType::of(frame) & FrameType::unfinished) == 0) return;  // a call from C++
    finish_frames(frame);
  }
  thread->zero_stack()->set_sp(frame->as_interpreter_frame()->interpreter_state()->stack_limit() + 1);
}

#define VM_CALL(thread, call)        \
  ready(thread);                     \
  (thread)->set_last_Java_frame();   \
  call;                              \
  (thread)->reset_last_Java_frame();

JRT_ENTRY(static void, wasm_jit_at_safepoint(JavaThread* current)) {}
JRT_END

// Browsers begin with quickly made, slow code and replace a function that
// is used much, but not where it is running: a loop that goes on and on would
// stay slow. So a frame that is in the same code for 1, 2, 4, 8... ticks leaves
// it, and the interpreter gets back in at the loop's next round. Nobody tells when
// the better code is there: it may take a busy machine long, and each thread has
// its own.
class WasmJitTicker : public PeriodicTask {
 public:
  static const int interval = 20;
  static volatile int ticks;
  WasmJitTicker() : PeriodicTask(interval) {}
  void task() {
    ticks = ticks + 1;
    WasmJit::arm_computing_threads();
  }
};

volatile int WasmJitTicker::ticks = 0;
int WasmJit::ticks() { return WasmJitTicker::ticks; }

// Each looks at the host then (HostWait), finds that there is nothing to do, and
// disarms its poll.
void WasmJit::arm_computing_threads() {
  // C code gets to its poll in the VM's functions, if it calls them.
  const bool in_native = HostWait::pending();
  ThreadsListHandle threads;
  for (JavaThread* thread : threads) {
    JavaThreadState state = thread->thread_state();
    if (state == _thread_in_Java || (in_native && state == _thread_in_native)) SafepointMechanism::arm_local_poll(thread);
  }
}

static bool reserve_table(bool for_code);

void WasmJit::initialize() {
  if (UseWasmJIT && !UseSerialGC && !UseParallelGC && !UseG1GC) {
    // Compiled code writes the barriers of these three.
    warning("Hot methods are compiled with the serial, parallel and G1 collectors only: with this one all is interpreted, which is many times slower");
    FLAG_SET_ERGO(UseWasmJIT, false);
  }
  // While there are few threads: a host makes them all agree on the slots.
  if (!reserve_table(UseWasmJIT)) FLAG_SET_ERGO(UseWasmJIT, false);
  // Without compiled code too: threads that compute look at the host by it.
  (new WasmJitTicker())->enroll();
}

static thread_local struct {
  interpreterState istate;
  WasmEntry* entry;
  int tick, stayed;
} last_tick;

// Gives 0 to go on, 1 for an exception, 2 to leave the code.
static int jit_safepoint(interpreterState istate, int at) {
  JavaThread* thread = istate->thread();
  VM_CALL(thread, wasm_jit_at_safepoint(thread));
  if (int result = call_result(thread)) return result;
  WasmEntry* entry = (WasmEntry*) (intptr_t) at;
  int tick = WasmJitTicker::ticks;
  if (last_tick.tick == tick) return 0;
  bool same = last_tick.istate == istate && last_tick.entry == entry && last_tick.tick == tick - 1;
  last_tick.istate = istate;
  last_tick.entry = entry;
  last_tick.tick = tick;
  last_tick.stayed = same ? last_tick.stayed + 1 : 0;
  if (last_tick.stayed == 0 || !is_power_of_2(last_tick.stayed)) return 0;
  // With something on the expression stack enter_loop would not take it back.
  return istate->stack() == istate->stack_base() - 1 ? 2 : 0;
}

// With PrintWasmJIT: what compiled code still asks the interpreter for, each
// time its count has doubled. Races make a count wrong, no more.
static void note_slow(const char* what, Method* method, int bci) {
  static const int size = 4096;
  static struct { Method* method; const char* what; int bci; int count; } notes[size];
  unsigned at = ((unsigned) (intptr_t) method * 31 + (unsigned) (intptr_t) what * 7 + (unsigned) bci) * 2654435761u >> 20;
  for (int i = 0; i < 16; i++, at = (at + 1) % size) {
    if (notes[at].method == nullptr) {
      notes[at].method = method;
      notes[at].what = what;
      notes[at].bci = bci;
    }
    if (notes[at].method != method || notes[at].bci != bci || notes[at].what != what) continue;
    int count = ++notes[at].count;
    if (count >= 1024 && is_power_of_2(count)) {
      ResourceMark rm;
      tty->print_cr("wasm jit: %d times %s %s @%d %s", count, what, method->external_name(), bci,
                    bci < 0 ? "" : Bytecodes::name(method->java_code_at(bci)));
    }
    return;
  }
}

// What a method handle's invokeBasic, linkToStatic and so on call, with the
// arguments as that takes them. Null: leave it to HotSpot's own code.
static Method* handle_target(interpreterState istate, Method* intrinsic) {
  intptr_t* stack = istate->stack();
  switch (intrinsic->intrinsic_id()) {
    case vmIntrinsics::_invokeBasic: {
      oop handle = cast_to_oop(stack[intrinsic->size_of_parameters()]);
      if (handle == nullptr) return nullptr;
      oop member = java_lang_invoke_LambdaForm::vmentry(java_lang_invoke_MethodHandle::form(handle));
      return (Method*) java_lang_invoke_MemberName::vmtarget(member);
    }
    case vmIntrinsics::_linkToStatic:
    case vmIntrinsics::_linkToSpecial: {
      Method* target = (Method*) java_lang_invoke_MemberName::vmtarget(cast_to_oop(stack[1]));
      if (!target->is_static() && stack[1 + target->size_of_parameters()] == 0) return nullptr;
      istate->set_stack(stack + 1);
      return target;
    }
    default:
      return nullptr;
  }
}

// ---- natives that need no frame ---------------------------------------------

// These answer from the caller's expression stack, without a change of the
// thread's state, or leave it to the native method. They reach no safepoint and
// throw nothing. A method gets the one for it as its way to be called when
// compiled code first calls it (jit_call_any).

static int call_native(interpreterState istate, Method* callee);

template <typename T> static inline int answer(interpreterState istate, int parameters, T value) {
  // The result begins where the first argument is.
  intptr_t* first = istate->stack() + parameters;
  if (sizeof(T) > sizeof(intptr_t)) first--;
  memcpy(first, &value, sizeof(T));
  return 0;
}

// The one hash of an object, if it has it already.
static inline intptr_t known_hash(oop object) {
  markWord mark = object->mark_acquire();
  return UseObjectMonitorTable || !mark.has_monitor() ? mark.hash() : 0;
}

static inline Klass* class_of(oop mirror) { return mirror == nullptr ? nullptr : java_lang_Class::as_Klass(mirror); }

static int native_hash(interpreterState istate, Method* callee) {
  oop object = cast_to_oop(istate->stack()[1]);
  intptr_t hash = object == nullptr ? 0 : known_hash(object);
  if (hash == 0) return call_native(istate, callee);
  return answer(istate, 1, (jint) hash);
}

static int native_get_referent(interpreterState istate, Method* callee) {
  oop reference = cast_to_oop(istate->stack()[1]);
  // G1 has to hear of a referent that is taken while it marks.
  if (reference == nullptr || UseG1GC) return call_native(istate, callee);
  return answer(istate, 1, *(intptr_t volatile*) reference->field_addr<intptr_t>(java_lang_ref_Reference::referent_offset()));
}

static int native_refers_to(interpreterState istate, Method* callee) {
  oop reference = cast_to_oop(istate->stack()[2]);
  if (reference == nullptr) return call_native(istate, callee);
  intptr_t referent = *(intptr_t volatile*) reference->field_addr<intptr_t>(java_lang_ref_Reference::referent_offset());
  return answer(istate, 2, (jint) (referent == istate->stack()[1]));
}

static int native_is_instance(interpreterState istate, Method* callee) {
  oop object = cast_to_oop(istate->stack()[1]);
  Klass* klass = class_of(cast_to_oop(istate->stack()[2]));
  if (klass == nullptr) return call_native(istate, callee);
  return answer(istate, 2, (jint) (object != nullptr && object->klass()->is_subtype_of(klass)));
}

static int native_is_assignable(interpreterState istate, Method* callee) {
  Klass* from = class_of(cast_to_oop(istate->stack()[1]));
  Klass* klass = class_of(cast_to_oop(istate->stack()[2]));
  if (klass == nullptr || from == nullptr) return call_native(istate, callee);
  return answer(istate, 2, (jint) from->is_subtype_of(klass));
}

static int native_superclass(interpreterState istate, Method* callee) {
  Klass* klass = class_of(cast_to_oop(istate->stack()[1]));
  if (klass == nullptr || !klass->is_instance_klass() || klass->is_interface()) return call_native(istate, callee);
  Klass* super = klass->java_super();
  return answer(istate, 1, super == nullptr ? (intptr_t) 0 : cast_from_oop<intptr_t>(super->java_mirror()));
}

static int native_nano_time(interpreterState istate, Method*) { return answer(istate, 0, (jlong) os::javaTimeNanos()); }
static int native_millis(interpreterState istate, Method*) { return answer(istate, 0, (jlong) os::javaTimeMillis()); }

static inline intptr_t finish_object(HeapWord* memory, Klass* klass) {
  oopDesc::set_mark(memory, markWord::prototype());
  oopDesc::release_set_klass(memory, klass);
  OrderAccess::storestore();
  return (intptr_t) memory;
}

static int native_allocate(interpreterState istate, Method* callee) {
  Klass* klass = class_of(cast_to_oop(istate->stack()[1]));
  if (!UseTLAB || klass == nullptr || !klass->is_instance_klass()) return call_native(istate, callee);
  InstanceKlass* of = InstanceKlass::cast(klass);
  if (!of->is_initialized() || !of->can_be_fastpath_allocated()) return call_native(istate, callee);
  size_t size = of->size_helper();
  HeapWord* memory = istate->thread()->tlab().allocate(size);
  if (memory == nullptr) return call_native(istate, callee);
  const int header = oopDesc::header_size();
  memset(memory + header, 0, (size - header) * HeapWordSize);
  return answer(istate, 2, finish_object(memory, klass));
}

static int native_clone(interpreterState istate, Method* callee) {
  oop object = cast_to_oop(istate->stack()[1]);
  if (!UseTLAB || object == nullptr) return call_native(istate, callee);
  Klass* klass = object->klass();
  if (!klass->is_cloneable() || klass->has_finalizer() ||
      (klass->is_instance_klass() && InstanceKlass::cast(klass)->reference_type() != REF_NONE)) {
    return call_native(istate, callee);
  }
  size_t size = object->size();
  HeapWord* memory = istate->thread()->tlab().allocate(size);
  if (memory == nullptr) return call_native(istate, callee);
  // Other threads may be writing: no value may come in halves.
  Copy::conjoint_jlongs_atomic((jlong*) cast_from_oop<HeapWord*>(object), (jlong*) memory, size / (sizeof(jlong) / HeapWordSize));
  return answer(istate, 1, finish_object(memory, klass));
}

static CompiledCall native_code(Method* method) {
  switch (method->intrinsic_id()) {
    case vmIntrinsics::_hashCode:
    case vmIntrinsics::_identityHashCode:          return native_hash;
    case vmIntrinsics::_Reference_get0:            return native_get_referent;
    case vmIntrinsics::_Reference_refersTo0:
    case vmIntrinsics::_PhantomReference_refersTo0: return native_refers_to;
    case vmIntrinsics::_isInstance:                return native_is_instance;
    case vmIntrinsics::_isAssignableFrom:          return native_is_assignable;
    case vmIntrinsics::_getSuperclass:             return native_superclass;
    case vmIntrinsics::_nanoTime:                  return native_nano_time;
    case vmIntrinsics::_currentTimeMillis:         return native_millis;
    case vmIntrinsics::_allocateInstance:          return native_allocate;
    case vmIntrinsics::_clone:                     return native_clone;
    default:                                       return call_native;
  }
}

static void compile(Method* method, int bci);
static void call_by_default(Method* method, WasmEntry* entry);
static bool has_slot(int index, int calls = 1);

// A call that goes on on another of the engine's stacks.
struct ElsewhereCall {
  interpreterState caller;
  Method* callee;
  int index, result;
  static void run(void* call) {
    ElsewhereCall* self = (ElsewhereCall*) call;
    JavaThread* thread = self->caller->thread();
    // The code looks for this much itself, and would come here again for more.
    thread->zero_stack()->extend(AtomicAccess::load(&self->callee->wasm_entries()->frame_words));
    self->result = ((CompiledCall) self->index)(self->caller, self->callee);
  }
};

// The arguments are on the frame's expression stack; the result takes their
// place. Like the frame manager's main loop.
static int jit_call_any(interpreterState istate, Method* callee) {
  if (callee->is_method_handle_intrinsic()) {
    Method* target = handle_target(istate, callee);
    if (target != nullptr) return ((CompiledCall) target->wasm_call())(istate, target);
  } else if (callee->is_native() && !callee->is_synchronized()) {
    CompiledCall code = native_code(callee);
    if (!JvmtiExport::has_redefined_a_class()) callee->set_wasm_call((void*) code);
    return code(istate, callee);
  }
  JavaThread* thread = istate->thread();
  ZeroStack* stack = thread->zero_stack();
  ready(thread);
  ZeroStackLimitMark mark(stack);
  thread->reset_last_Java_frame();
  stack->set_sp(istate->stack() + 1);
  WasmEntry* entry = callee->wasm_entries();
  if (JvmtiExport::has_redefined_a_class()) {
    // Code that was running has the old address.
    if (callee->is_old()) callee = callee->get_new_method();
    entry = nullptr;
  }
  // Read once: another thread may compile the method again at any moment.
  const int index = entry == nullptr || entry->bci != 0 ? 0 : AtomicAccess::load_acquire(&entry->index);
  if (index > 0 && entry->exits < WasmJITRecompileExits && has_slot(index)) {
    // The code found no room for its frame. This makes room, or throws.
    int words = AtomicAccess::load(&entry->frame_words);
    if (!stack->extend(words) && stack->available_words() >= words) {
      ElsewhereCall call = { istate, callee, index, 0 };
      if (stack->run_elsewhere(ElsewhereCall::run, &call)) return call.result;
    }
    stack->overflow_check(words, thread);
    return thread->has_pending_exception() ? (int) pending : ((CompiledCall) index)(istate, callee);
  }
  if (entry == nullptr && (callee->is_getter() || callee->is_setter() || callee->is_empty_method()) &&
      ++*callee->wasm_calls_addr() >= WasmJITCallThreshold) {
    // The interpreter has entries of its own for these, which do not count.
    compile(callee, 0);
  }
  if (PrintWasmJIT) note_slow("called by the interpreter's entry", callee, -1);
  stack->invoke(callee, callee->from_interpreted_entry(), thread);
  return call_result(thread);
}

static int call_native(interpreterState istate, Method* callee) {
  JavaThread* thread = istate->thread();
  ZeroStack* stack = thread->zero_stack();
  ready(thread);
  ZeroStackLimitMark mark(stack);
  thread->reset_last_Java_frame();
  stack->set_sp(istate->stack() + 1);
  if (PrintWasmJIT) note_slow("called the native", callee, -1);
  if (callee->is_old()) callee = callee->get_new_method();
  stack->invoke(callee, callee->from_interpreted_entry(), thread);
  return call_result(thread);
}

void* WasmJit::default_call() { return (void*) jit_call_any; }

// Goes on with a method whose code gave up, or has a pending exception. The code
// left out of the frame what only the interpreter needs.
static int jit_finish_call(interpreterState istate, int result) {
  JavaThread* thread = istate->thread();
  ready(thread);
  Method* method = istate->method();
  if (PrintWasmJIT) note_slow(result == WasmJit::exception ? "had an exception in" : "left", method, istate->bcp() - method->code_base());
  istate->set_constants(method->constants()->cache());
  istate->set_prev_link(nullptr);
  istate->set_callee(nullptr);
  istate->set_msg(result == WasmJit::exception ? BytecodeInterpreter::method_resume
                                               : BytecodeInterpreter::deopt_resume2);
  // The next call finds that it has to be compiled again.
  WasmEntry* entry = method->wasm_entries();
  if (entry != nullptr && entry->exits >= WasmJITRecompileExits) call_by_default(method, entry);
  ZeroInterpreter::main_loop(0, thread);
  return call_result(thread);
}

// After a call that did not give 0: gives with which WasmJit::Result to leave. The
// interpreter goes on behind the call, at the bci in the upper half of `where`, with as
// many slots on its expression stack as the lower half says.
static int jit_after_call(interpreterState istate, int where) {
  JavaThread* thread = istate->thread();
  if (thread->has_pending_exception()) return WasmJit::exception;
  ready(thread);
  istate->set_bcp(istate->method()->code_base() + (where >> 16));
  istate->set_stack(istate->stack_base() - 1 - (where & 0xffff));
  return WasmJit::resume;
}

// Whether code of this method may have the address of the class: it must not
// be unloaded before the method is.
static bool lives_as_long(Klass* klass, Method* method) {
  ClassLoaderData* data = klass->class_loader_data();
  return data == method->method_holder()->class_loader_data() || data->is_permanent_class_loader_data();
}

// What an interface call reaches for a receiver of this class, or null if the
// interpreter has to throw an exception.
static Method* interface_target(ResolvedMethodEntry* entry, Klass* klass) {
  if (entry->is_vfinal()) {
    return klass->is_subtype_of(entry->interface_klass()) ? entry->method() : nullptr;
  }
  Method* method = entry->method();
  InstanceKlass* holder = method->method_holder();
  InstanceKlass* refc = entry->interface_klass();
  itableOffsetEntry* found = nullptr;
  bool implements = false;
  for (itableOffsetEntry* e = (itableOffsetEntry*) ((InstanceKlass*) klass)->start_of_itable();
       e->interface_klass() != nullptr; e++) {
    if (e->interface_klass() == refc) implements = true;
    if (e->interface_klass() == holder) found = e;
    if (implements && found != nullptr) return found->first_method_entry(klass)[method->itable_index()].method();
  }
  return nullptr;
}

// Each interface call has one of these: classes and their methods, each pair in
// one word for the code that compares them.
struct WasmCallCache {
  enum { size = 4, shift = 6 };
  volatile int64_t targets[size];  // the class below, the method above
  WasmCallCache* next;
  // The code computes this too, see call_target.
  volatile int64_t* place(Klass* klass) {
    return &targets[((uintptr_t) klass >> shift) % size];
  }
};

// What a thread's interface calls found. The search goes through all interfaces
// of a class.
static thread_local struct {
  struct { Klass* klass; ResolvedMethodEntry* entry; Method* target; } found[1024];
  int unloads;
  unsigned misses;
} interfaces;

static int jit_find_interface(interpreterState istate, int index, int cache) {
  ResolvedMethodEntry* entry = istate->method()->constants()->cache()->resolved_method_entry_at(index);
  oop receiver = cast_to_oop(istate->stack()[entry->number_of_parameters()]);
  Klass* klass = receiver->klass();
  if (interfaces.unloads != WasmJit::unloads()) {
    // The next class or call at an address is another one.
    memset(interfaces.found, 0, sizeof(interfaces.found));
    interfaces.unloads = WasmJit::unloads();
  }
  auto& found = interfaces.found[(((uintptr_t) klass >> 3) ^ ((uintptr_t) klass >> 11) ^ ((uintptr_t) entry >> 2)) % 1024];
  if (found.klass != klass || found.entry != entry) {
    Method* target = interface_target(entry, klass);
    if (target == nullptr) return 0;
    found.klass = klass;
    found.entry = entry;
    found.target = target;
  }
  Method* callee = found.target;
  // With more classes than the call has places for, they are not written each
  // time: that takes longer than this search.
  volatile int64_t* own = ((WasmCallCache*) cache)->place(klass);
  if ((AtomicAccess::load(own) == 0 || ++interfaces.misses % 16 == 0) && lives_as_long(klass, istate->method())) {
    AtomicAccess::store(own, ((int64_t) (intptr_t) callee << 32) | (uint32_t) (intptr_t) klass);
  }
  return (int) (intptr_t) callee;
}

// What MethodHandle.linkToInterface calls, or null if an exception has to be thrown.
static int jit_find_linked(oopDesc* member, oopDesc* receiver) {
  Klass* holder = java_lang_Class::as_Klass(java_lang_invoke_MemberName::clazz(member));
  InstanceKlass* klass = InstanceKlass::cast(receiver->klass());
  for (itableOffsetEntry* e = (itableOffsetEntry*) klass->start_of_itable(); e->interface_klass() != nullptr; e++) {
    if (e->interface_klass() != holder) continue;
    return (int) (intptr_t) e->first_method_entry(klass)[java_lang_invoke_MemberName::vmindex(member)].method();
  }
  return 0;
}

// Allocation gives the object, or null with a pending exception.
static inline oopDesc* take_result(JavaThread* thread) {
  if (thread->has_pending_exception()) return nullptr;
  oop result = thread->vm_result_oop();
  thread->set_vm_result_oop(nullptr);
  return (oopDesc*) result;
}

// The same for compiled code, which takes `popped` slots off its expression stack for
// the object. When a class has been given other methods meanwhile the code may not go on
// (see changed), and that gives null too: the interpreter then goes on behind the bytecode.
static int allocated(interpreterState istate, int popped) {
  oopDesc* object = take_result(istate->thread());
  if (object != nullptr && JvmtiExport::has_redefined_a_class()) {
    istate->set_bcp(istate->bcp() + Bytecodes::length_at(istate->method(), istate->bcp()));
    istate->set_stack(istate->stack() + popped - 1);
    istate->stack()[1] = (intptr_t) object;
    return 0;
  }
  return (int) (intptr_t) object;
}

static int jit_new(interpreterState istate, int index) {
  JavaThread* thread = istate->thread();
  VM_CALL(thread, InterpreterRuntime::_new(thread, istate->method()->constants(), index));
  return allocated(istate, 0);
}

static int jit_newarray(interpreterState istate, int type, int length) {
  JavaThread* thread = istate->thread();
  VM_CALL(thread, InterpreterRuntime::newarray(thread, (BasicType) type, length));
  return allocated(istate, 1);
}

static int jit_anewarray(interpreterState istate, int index, int length) {
  JavaThread* thread = istate->thread();
  VM_CALL(thread, InterpreterRuntime::anewarray(thread, istate->method()->constants(), index, length));
  return allocated(istate, 1);
}

// The lengths are on the expression stack, the last on top.
static int jit_multianewarray(interpreterState istate, int dimensions) {
  JavaThread* thread = istate->thread();
  static_assert(sizeof(jint) == wordSize, "as the VM takes them");
  VM_CALL(thread, InterpreterRuntime::multianewarray(thread, (jint*) istate->stack() + dimensions));
  return allocated(istate, dimensions);
}

static int jit_is_subtype(Klass* klass, int of) {
  Klass* super = (Klass*) (intptr_t) of;
  if (!klass->is_subtype_of(super)) return 0;
  // Compiled code looks there first.
  if (!super->can_be_primary_super()) klass->set_secondary_super_cache(super);
  return 1;
}

extern "C" void _Copy_conjoint_elements(const void* from, void* to, size_t size);  // os_linux_zero.cpp

// System.arraycopy for what it does not have to check element by element.
// Gives whether it is done; otherwise nothing has been.
static int jit_arraycopy(oopDesc* from, int from_index, oopDesc* to, int to_index, int length) {
  if (from == nullptr || to == nullptr || (from_index | to_index | length) < 0) return 0;
  Klass* klass = from->klass();
  const int layout = klass->layout_helper();
  if (layout >= Klass::_lh_neutral_value) return 0;  // no array
  const bool objects = !Klass::layout_helper_is_typeArray(layout);
  if (klass != to->klass()) {
    if (!objects || !to->klass()->is_objArray_klass()) return 0;
    if (!ObjArrayKlass::cast(klass)->element_klass()->is_subtype_of(ObjArrayKlass::cast(to->klass())->element_klass())) return 0;
  }
  arrayOop source = arrayOop(from), target = arrayOop(to);
  if ((unsigned) from_index + (unsigned) length > (unsigned) source->length() ||
      (unsigned) to_index + (unsigned) length > (unsigned) target->length()) return 0;
  if (length == 0) return 1;
  int shift = Klass::layout_helper_log2_element_size(layout);
  int base = Klass::layout_helper_header_size(layout);
  address start = (address) to + base + ((size_t) to_index << shift);
  address origin = (address) from + base + ((size_t) from_index << shift);
  const size_t size = (size_t) length << shift;
  if (objects) {
    CardTableBarrierSet::barrier_set()->write_ref_array_pre((oop*) start, length, false);
    _Copy_conjoint_elements(origin, start, size);
    CardTableBarrierSet::barrier_set()->write_ref_array((HeapWord*) start, length);
    return 1;
  }
  // The engine's own copy is the quicker one for much, but may move bytes one by
  // one: other threads must not see half an element.
  if (shift == 0 && size > 2 * K) {
    memmove(start, origin, size);
  } else {
    _Copy_conjoint_elements(origin, start, size);
  }
  return 1;
}

// Locks without entering the VM, if nobody else has the lock.
static inline bool lock_quickly(JavaThread* thread, BasicObjectLock* lock) {
  return ObjectSynchronizer::quick_enter(lock->obj(), lock->lock(), thread);
}

// The lock of a synchronized method, whose frame is new. Gives a call_result.
static int jit_lock_method(interpreterState istate, int) {
  JavaThread* thread = istate->thread();
  BasicObjectLock* lock = &istate->monitor_base()[-1];
  if (lock_quickly(thread, lock)) return 0;
  // As the interpreter does on entry. Compiled code has not written these two.
  istate->set_bcp(istate->method()->code_base());
  istate->set_stack(istate->stack_base() - 1);
  thread->set_do_not_unlock_if_synchronized(true);
  VM_CALL(thread, InterpreterRuntime::monitorenter(thread, lock));
  if (thread->has_pending_exception()) return pending;
  thread->set_do_not_unlock_if_synchronized(false);
  return call_result(thread);
}

// Before a method returns. Gives 0, with nothing done, if the interpreter has to
// do it: it throws an exception for monitors that were not locked and unlocked
// in pairs.
static int jit_unlock_method(interpreterState istate, int) {
  BasicObjectLock* end = istate->monitor_base();
  BasicObjectLock* own = istate->method()->is_synchronized() ? --end : nullptr;
  for (BasicObjectLock* lock = (BasicObjectLock*) istate->stack_base(); lock < end; lock++) {
    if (lock->obj() != nullptr) return 0;
  }
  if (own != nullptr) {
    if (own->obj() == nullptr) return 0;
    InterpreterRuntime::monitorexit(own);
  }
  return 1;
}

// The object is on top of the expression stack. Gives a call_result; if that says
// that the interpreter has to go on, it will do so behind this bytecode.
static int jit_monitorenter(interpreterState istate, int) {
  JavaThread* thread = istate->thread();
  oop lockee = cast_to_oop(istate->stack()[1]);
  BasicObjectLock* entry = nullptr;
  for (BasicObjectLock* lock = (BasicObjectLock*) istate->stack_base(); lock != istate->monitor_base(); lock++) {
    if (lock->obj() == nullptr) entry = lock;
    else if (lock->obj() == lockee) break;
  }
  if (entry == nullptr) {
    // Another monitor, as in the frame manager's main loop.
    ready(thread);
    ZeroStack* stack = thread->zero_stack();
    int words = frame::interpreter_frame_monitor_size();
    thread->reset_last_Java_frame();
    if (stack->available_words() < words) {
      ZeroStack::handle_overflow(thread);
      return pending;
    }
    // It takes nothing of the engine's stack, so the limit, which is about that, does
    // not count. The stack may end below it: the next call finds that and extends it.
    stack->alloc(words * wordSize);
    for (intptr_t* p = istate->stack() + 1; p < istate->stack_base(); p++) *(p - words) = *p;
    istate->set_stack_limit(istate->stack_limit() - words);
    istate->set_stack(istate->stack() - words);
    istate->set_stack_base(istate->stack_base() - words);
    entry = (BasicObjectLock*) istate->stack_base();
  }
  entry->set_obj(lockee);
  if (lock_quickly(thread, entry)) return 0;
  VM_CALL(thread, InterpreterRuntime::monitorenter(thread, entry));
  int result = call_result(thread);
  if (result == changed) {
    istate->set_bcp(istate->bcp() + 1);
    istate->set_stack(istate->stack() + 1);
  }
  return result;
}

// Gives whether the object was locked in this frame.
static int jit_monitorexit(interpreterState istate, int object) {
  for (BasicObjectLock* lock = (BasicObjectLock*) istate->stack_base(); lock != istate->monitor_base(); lock++) {
    if (cast_from_oop<int>(lock->obj()) == object) {
      InterpreterRuntime::monitorexit(lock);
      return 1;
    }
  }
  return 0;
}

// Before a reference is written over while G1 marks: what it led to is marked too.
static int jit_before_store(address at, int) {
#if INCLUDE_G1GC
  G1BarrierSet::enqueue((oop*) at);
#endif
  return 0;
}

static float jit_frem(float a, float b) { return fmodf(a, b); }
static double jit_drem(double a, double b) { return fmod(a, b); }

// The C library's fmaf rounds twice where the sum lies half way between two floats.
float WasmJit::fmaF(float a, float b, float c) {
  const double product = (double) a * b, sum = product + c;  // the product is exact
  if (!isfinite(sum)) return (float) sum;
  // What the sum lost: Knuth's two-sum. Odd in its last bit, it is on the right side of any half way.
  const double part = sum - product, lost = (product - (sum - part)) + (c - part);
  jlong bits = jlong_cast(sum);
  if (lost != 0 && (bits & 1) == 0) bits += (lost > 0) == (sum > 0) ? 1 : -1;
  return (float) jdouble_cast(bits);
}

// And its fma gives a product that is too small for a double the sign of the zero
// that is added.
double WasmJit::fmaD(double a, double b, double c) {
  return c == 0 && a != 0 && b != 0 ? a * b : fma(a, b, c);
}

namespace {

// All of the above that code calls by name, see call().
enum Helper {
  help_safepoint, help_find_interface, help_new, help_newarray,
  help_anewarray, help_is_subtype, help_monitorenter, help_monitorexit, help_frem, help_drem,
  help_call_any, help_finish_call, help_arraycopy, help_lock_method, help_unlock_method, help_find_linked,
  help_multianewarray, help_after_call, help_before_store, help_fmaF, help_fmaD, helper_count
};

static void* const helpers[] = {
  (void*) jit_safepoint, (void*) jit_find_interface, (void*) jit_new, (void*) jit_newarray, (void*) jit_anewarray, (void*) jit_is_subtype,
  (void*) jit_monitorenter, (void*) jit_monitorexit, (void*) jit_frem, (void*) jit_drem,
  (void*) jit_call_any, (void*) jit_finish_call, (void*) jit_arraycopy, (void*) jit_lock_method,
  (void*) jit_unlock_method, (void*) jit_find_linked, (void*) jit_multianewarray, (void*) jit_after_call,
  (void*) jit_before_store, (void*) WasmJit::fmaF, (void*) WasmJit::fmaD
};

// ---- a list ---------------------------------------------------------------

// A page may be nearly full while its methods get hot. A list that finds no memory to grow says
// so here and goes on: it counts, keeps what fits, and gives a zero for the rest. So the compiler
// needs no way out of its middle, but whoever used lists has to ask before they believe one, and
// before a loop whose end depends on one. With the lock held.
static bool lists_short = false;

template <typename T> class List {
  T* _data;
  int _length, _capacity;

 public:
  List() : _data(nullptr), _length(0), _capacity(0) {}
  ~List() { os::free(_data); }
  NONCOPYABLE(List);

  int length() const { return _length; }
  T* data() { return _data; }  // all of it only if no list was short
  T& operator[](int i) {
    if ((unsigned) i < (unsigned) _capacity) return _data[i];
    static T none;
    return none = T();
  }
  T& last(int i = 0) { return (*this)[_length - 1 - i]; }
  void clear() { _length = 0; }
  void truncate(int length) { _length = length; }

  void add(T value) {
    if (_length == _capacity && !lists_short) {
      int capacity = _capacity == 0 ? 16 : _capacity * 2;
      T* data = (T*) os::realloc((void*) _data, capacity * sizeof(T), mtCompiler);
      if (data != nullptr) {
        _data = data;
        _capacity = capacity;
      } else {
        lists_short = true;
      }
    }
    (*this)[_length++] = value;
  }
  void add_all(List<T>& other) {
    for (int i = 0; i < other._length; i++) add(other[i]);
  }
  void fill(int length, T value) {
    _length = 0;
    for (int i = 0; i < length; i++) add(value);
  }
  T* give_away() {
    T* data = _data;
    _data = nullptr;
    _length = _capacity = 0;
    return data;
  }
};

// ---- WebAssembly ----------------------------------------------------------

enum Type { I, L, F, D, A, type_count };  // int, long, float, double, object

static const byte_t wasm_type[] = { 0x7f, 0x7e, 0x7d, 0x7c, 0x7f };
static inline int slots(int type) { return type == L || type == D ? 2 : 1; }

enum Op {
  op_unreachable = 0x00, op_block = 0x02, op_loop = 0x03, op_if = 0x04, op_else = 0x05, op_end = 0x0b,
  op_br = 0x0c, op_br_if = 0x0d, op_br_table = 0x0e, op_return = 0x0f, op_call = 0x10, op_call_indirect = 0x11,
  op_drop = 0x1a, op_select = 0x1b, op_get = 0x20, op_set = 0x21, op_tee = 0x22,
  op_i32_load = 0x28, op_i64_load = 0x29, op_f32_load = 0x2a, op_f64_load = 0x2b,
  op_i32_load8_s = 0x2c, op_i32_load8_u = 0x2d, op_i32_load16_s = 0x2e, op_i32_load16_u = 0x2f,
  op_i32_store = 0x36, op_i64_store = 0x37, op_f32_store = 0x38, op_f64_store = 0x39,
  op_i32_store8 = 0x3a, op_i32_store16 = 0x3b,
  op_i32_const = 0x41, op_i64_const = 0x42, op_f32_const = 0x43, op_f64_const = 0x44,
  op_i32_eqz = 0x45, op_i32_eq = 0x46, op_i32_ne = 0x47, op_i32_lt_s = 0x48, op_i32_lt_u = 0x49,
  op_i32_gt_s = 0x4a, op_i32_gt_u = 0x4b, op_i32_le_s = 0x4c, op_i32_ge_s = 0x4e, op_i32_ge_u = 0x4f,
  op_i64_eq = 0x51, op_i64_ne = 0x52, op_i64_lt_s = 0x53, op_i64_gt_s = 0x55, op_i64_le_s = 0x57, op_i64_ge_s = 0x59,
  op_i64_eqz = 0x50,
  op_f32_eq = 0x5b, op_f32_ne = 0x5c, op_f32_lt = 0x5d, op_f32_gt = 0x5e, op_f32_le = 0x5f, op_f32_ge = 0x60,
  op_f64_eq = 0x61, op_f64_ne = 0x62, op_f64_lt = 0x63, op_f64_gt = 0x64, op_f64_le = 0x65, op_f64_ge = 0x66,
  op_i32_add = 0x6a, op_i32_sub = 0x6b, op_i32_mul = 0x6c, op_i32_div_s = 0x6d, op_i32_rem_s = 0x6f,
  op_i32_and = 0x71, op_i32_or = 0x72, op_i32_xor = 0x73, op_i32_shl = 0x74, op_i32_shr_s = 0x75, op_i32_shr_u = 0x76,
  op_i64_add = 0x7c, op_i64_sub = 0x7d, op_i64_mul = 0x7e, op_i64_div_s = 0x7f, op_i64_rem_s = 0x81,
  op_i64_and = 0x83, op_i64_or = 0x84, op_i64_xor = 0x85, op_i64_shl = 0x86, op_i64_shr_s = 0x87, op_i64_shr_u = 0x88,
  op_f32_neg = 0x8c, op_f32_add = 0x92, op_f32_sub = 0x93, op_f32_mul = 0x94, op_f32_div = 0x95,
  op_f64_abs = 0x99, op_f64_neg = 0x9a, op_f64_sqrt = 0x9f,
  op_f64_add = 0xa0, op_f64_sub = 0xa1, op_f64_mul = 0xa2, op_f64_div = 0xa3,
  op_i32_wrap = 0xa7, op_i64_extend_s = 0xac, op_i64_extend_u = 0xad,
  op_i32_from_f32 = 0xbc, op_i64_from_f64 = 0xbd, op_f32_from_bits = 0xbe, op_f64_from_bits = 0xbf,
  op_f32_from_i32 = 0xb2, op_f32_from_i64 = 0xb4, op_f32_demote = 0xb6,
  op_f64_from_i32 = 0xb7, op_f64_from_i64 = 0xb9, op_f64_promote = 0xbb,
  op_i32_extend8 = 0xc0, op_i32_extend16 = 0xc1, op_prefix = 0xfc, op_atomic = 0xfe
};

static const byte_t load_op[]  = { op_i32_load, op_i64_load, op_f32_load, op_f64_load, op_i32_load };
static const byte_t store_op[] = { op_i32_store, op_i64_store, op_f32_store, op_f64_store, op_i32_store };

// Types of functions that compiled code calls, by their place in the module.
enum CallType { sig_ii_i, sig_iii_i, sig_ff_f, sig_dd_d, sig_iiiii_i, sig_fff_f, sig_ddd_d };
static const byte_t signatures[] = {
  7,
  0x60, 2, 0x7f, 0x7f, 1, 0x7f,
  0x60, 3, 0x7f, 0x7f, 0x7f, 1, 0x7f,
  0x60, 2, 0x7d, 0x7d, 1, 0x7d,
  0x60, 2, 0x7c, 0x7c, 1, 0x7c,
  0x60, 5, 0x7f, 0x7f, 0x7f, 0x7f, 0x7f, 1, 0x7f,
  0x60, 3, 0x7d, 0x7d, 0x7d, 1, 0x7d,
  0x60, 3, 0x7c, 0x7c, 0x7c, 1, 0x7c
};

static const byte_t helper_types[] = {
  sig_ii_i, sig_iii_i, sig_ii_i, sig_iii_i, sig_iii_i, sig_ii_i, sig_ii_i, sig_ii_i,
  sig_ff_f, sig_dd_d, sig_ii_i, sig_ii_i, sig_iiiii_i, sig_ii_i, sig_ii_i, sig_ii_i, sig_ii_i, sig_ii_i,
  sig_ii_i, sig_fff_f, sig_ddd_d
};
STATIC_ASSERT(ARRAY_SIZE(helpers) == helper_count && ARRAY_SIZE(helper_types) == helper_count);

class Code : public List<byte_t> {
 public:
  void unsigned_leb(uint32_t v) {
    do {
      byte_t b = v & 0x7f;
      v >>= 7;
      add(v != 0 ? b | 0x80 : b);
    } while (v != 0);
  }
  void signed_leb(int64_t v) {
    while (true) {
      byte_t b = v & 0x7f;
      v >>= 7;
      if ((v == 0 && !(b & 0x40)) || (v == -1 && (b & 0x40))) {
        add(b);
        return;
      }
      add(b | 0x80);
    }
  }
  void bytes(const void* p, int n) {
    for (int i = 0; i < n; i++) add(((const byte_t*) p)[i]);
  }
  void section(int id, Code& content) {
    add(id);
    unsigned_leb(content.length());
    add_all(content);
  }
};

// ---- the compiler ---------------------------------------------------------

typedef uint64_t Vars;                 // a set of variables, by id
static const int max_tracked = 64;
static const int max_code_size = 8000; // as HotSpot's HugeMethodLimit
static const int max_blocks = 1500;

// A value on the expression stack, while compiling.
struct Value {
  byte_t type;
  enum Kind : byte_t { local, constant, memory } kind;
  bool in_memory;  // the frame has it too
  bool non_null;
  int index;       // of the wasm local
  int position;    // on the stack, in slots from the bottom
  int64_t bits;    // of the constant
};

// Which variables are in wasm locals, for a block: what it finds and leaves,
// and what of its own that takes.
struct Flow {
  Vars in, out;
  Vars gen, kill;  // has at the end, no longer has
  Vars use, live;  // loads what it found, or a later block does

  Flow() : in(0), out(0), gen(0), kill(0), use(0), live(0) {}
};

struct Block {
  int start, end;
  int order;       // in reverse postorder, -1: not reached
  int dominator;
  int forward;     // branches to it that go forward
  bool is_loop, needs_label, has_stack;
  List<int> successors;  // each distinct one once
  List<Value> stack;     // types on entry
  Flow vars, lengths;    // the values, and the lengths of arrays
  Vars dirty, written, cleaned;

  Block() : start(0), end(0), order(-1), dominator(-1), forward(0), is_loop(false), needs_label(false),
            has_stack(false), dirty(0), written(0), cleaned(0) {}
};

}  // namespace

class WasmCompiler {
  Method* _method;
  ConstantPool* _pool;
  ConstantPoolCache* _cache;
  WasmEntry* _entry;
  address _base;
  int _size;
  const char* _failure;

  List<byte_t> _own_raw;      // opcodes as they were when compilation began
  byte_t* _raw;               // the same, or those of the method that is being inlined
  List<byte_t> _leader;       // 1: a block starts here
  List<byte_t> _exit;         // 1: left to the interpreter
  List<int> _block_at;
  Block* _blocks;
  int _block_count;
  List<int> _order;           // blocks in reverse postorder

  Code _code;                 // the function's instructions
  int _body_at;               // where the body begins in them, once it is finished
  List<byte_t> _locals;       // wasm types, after the parameters
  List<int> _stack_local;     // for stack position and type
  List<int> _java_local;      // for java slot and type: id, or -1
  List<int> _var_local;       // for id: wasm local
  List<int> _var_slot;
  List<byte_t> _var_type;
  List<int> _var_length;      // wasm local for the length of the array, or 0
  List<int> _temps[type_count];
  int _temps_used[type_count];
  List<int> _labels;          // what is open: block, ~block for a loop, or no_label
  static const int no_label = 0x7fffffff, end_label = 0x7ffffffe;

  List<int> _own_calls;       // where the code calls the method itself: places in it of the function's number

  int _thread, _sb;           // wasm locals
  int _depth;                 // stack slots in use
  List<Value> _stack;
  Vars _available, _killed, _gen_use, _non_null;
  Vars _dirty, _cleaned;      // not in the frame yet, or was written to it
  Vars _lengths, _lengths_killed, _lengths_use;
  Vars _object_vars;
  bool _this_is_constant;
  bool _copies;                            // small methods into this one
  int _bci, _next;
  Block* _block;
  bool _ended;                // the block's rest is unreachable

  // The method that is being inlined, if any.
  static const int slow_label = 0x40000000;  // and after it, where methods end
  static const int max_inline_depth = 6;
  static const int max_inline_size = 70;     // bytes of a method
  static const int max_inline_work = 160;    // bytecodes for one call
  static const int max_inline_total = 3000;  // and for a whole compilation
  static const int max_guard_size = 160, max_access_depth = 12, max_access_work = 400;  // of a VarHandle's access
  static const int inline_stack = 64;        // slots that the frame does not have
  int _inline_depth, _inline_work, _inline_total;
  bool _inline_failed;
  bool _stored;               // it has changed something on this path
  bool _return_stored;        // or on one that returned
  int _returns, _result;
  BasicType _result_type;
  bool _inline_constructor;   // the method that is being inlined is one
  int _most_depth, _most_work;
  Method* _linked;            // what the guard that is being inlined calls for this handle
  int _linked_bci;            // and where
  List<Value>* _inline_locals;
  List<int> _inline_pool[type_count];
  int _inline_used[type_count];

  // ---- bytecodes ----
  address at(int bci) const { return _base + bci; }
  Bytecodes::Code raw(int bci) { return (Bytecodes::Code) _raw[bci]; }
  Bytecodes::Code code(int bci) { return Bytecodes::java_code(raw(bci)); }
  int s2(int bci) const { return (int16_t) Bytes::get_Java_u2(at(bci)); }
  int u2_at(int bci) const { return Bytes::get_Java_u2(at(bci)); }
  int s4(int bci) const { return (int32_t) Bytes::get_Java_u4(at(bci)); }
  int cache_index(int bci) const { return Bytes::get_native_u2(at(bci + 1)); }
  int length_at(int bci);

  // ---- emitting ----
  void op(int o) { _code.add(o); }
  void op_index(int o, int i) { _code.add(o); _code.unsigned_leb(i); }
  void get(int l) { op_index(op_get, l); }
  void set(int l) { op_index(op_set, l); }
  void tee(int l) { op_index(op_tee, l); }
  void i32(int v) { op(op_i32_const); _code.signed_leb(v); }
  void i32(const void* p) { i32((int) (intptr_t) p); }
  void i64(int64_t v) { op(op_i64_const); _code.signed_leb(v); }
  void access(int o, int offset, int align = 2) { op(o); _code.unsigned_leb(align); _code.unsigned_leb(offset); }
  void atomic(int o, int offset, int align) { op(op_atomic); access(o, offset, align); }
  void fence() { op(op_atomic); op(0x03); op(0); }
  void begin(int o, int type = 0x40, int label = no_label) { op(o); op(type); _labels.add(label); }
  void otherwise() { op(op_else); }
  void end() { op(op_end); _labels.truncate(_labels.length() - 1); }
  void branch(int o, int label) { op_index(o, label_depth(label)); }
  int label_depth(int label);
  void call_slot(int type) {
    op_index(op_call_indirect, type);
    op(0);
  }
  void call(Helper helper) {
    i32(helpers[helper]);
    call_slot(helper_types[helper]);
  }
  void call_own() {
    op(op_call);
    // In a module with others its number is another, see build_module.
    _own_calls.add(_code.length());
    for (int i = 0; i < 5; i++) op(i < 4 ? 0x80 : 0);
  }
  void finish_loop(Code& body);
  void finish_method(Code& body);
  void call_method(Method* callee);
  int new_local(int type) { _locals.add(wasm_type[type]); return _locals.length() + 1; }
  int temp(int type) {
    if (_temps_used[type] == _temps[type].length()) _temps[type].add(new_local(type));
    return _temps[type][_temps_used[type]++];
  }

  // ---- the frame ----
  static const int next_frame_offset = (int) sizeof(BytecodeInterpreter) + wordSize;  // of a ZeroFrame, from the state
  int frame_size() const { return (int) sizeof(BytecodeInterpreter); }
  int locals_offset(int slot) const {
    // InterpreterFrame::build: locals, next frame, frame type, state.
    return frame_size() + 2 * wordSize + (_method->max_locals() - 1 - slot) * wordSize;
  }
  int local_offset(int slot, int type) const { return locals_offset(slot + slots(type) - 1); }
  int stack_offset(int position) const {  // of the slot at this position, from _sb
    return (_method->max_stack() + 2 - position - 1) * wordSize;
  }
  int value_offset(const Value& v) const { return stack_offset(v.position + slots(v.type) - 1); }
  void load_stack_base();

  // ---- the expression stack ----
  void push(int type, bool non_null = false);  // from the wasm stack
  void push_value(Value v);
  void push_local(int type, int index, bool non_null);
  void push_constant(int type, int64_t bits);
  void push_memory(int type);
  Value pop();
  Value& peek(int i = 0) { return _stack.last(i); }
  void use(const Value& v);
  void pop_use() { Value v = pop(); use(v); }
  int in_local(const Value& v);
  bool is_used(int local);
  void settle();                          // every value in its own local
  void write_stack(bool remember);
  void write_state(int bci, bool remember);
  void after_safepoint();
  void reload();                          // the same, in one branch of the code

  // ---- Java locals ----
  int variable(int slot, int type);
  static Vars bit(int id) { return id < max_tracked ? (Vars) 1 << id : 0; }
  void forget(int slot);
  void forget_objects();
  void load_variables(Vars vars);
  void load_lengths(Vars vars);
  void write_variables(Vars vars);
  int array_variable(const Value& v);
  int known_length(const Value& v);
  int array_length(const Value& v);
  void set_length(int id);
  void load_local(int slot, int type);
  void store_local(int slot, int type);
  void increment(int slot, int by);

  // ---- leaving ----
  void leave(int bci, bool count = false);
  void leave_if() {
    if (_inline_depth > 0) return slow(op_br_if);
    begin(op_if);
    leave(_bci);
    end();
  }
  // Below a test for null of what jit_new and the others gave.
  void check_allocated() {
    STATIC_ASSERT(WasmJit::resume == 0 && WasmJit::exception == 1);
    begin(op_if);
    get(_thread);
    access(op_i32_load, in_bytes(JavaThread::pending_exception_offset()));
    i32(0);
    op(op_i32_ne);
    leave_function();
    end();
  }
  void check_call(int parameters, int tos);
  // With the WasmJit::Result on the wasm stack. What follows the body depends on the function, see add_functions.
  void leave_function() { branch(op_br, end_label); }
  void null_check(int depth);
  void is_not_null(int depth);
  void check_index(int array_depth, int index);

  // Whether a vtable has the target, or there is only one. An interface's call
  // of a method of Object is never marked as an interface's (cpCache.cpp).
  static bool is_virtual(Bytecodes::Code c, ResolvedMethodEntry* entry) {
    return c == Bytecodes::_invokevirtual || (c == Bytecodes::_invokeinterface && entry->is_forced_virtual());
  }

  // ---- translation ----
  bool must_exit(int bci);
  bool find_blocks();
  void find_successors(int b);
  void add_successor(int b, int bci);
  bool order_blocks();
  int intersect(int a, int b);
  bool dominates(int a, int b);
  bool is_back(int from, int to) { return _blocks[to].order <= _blocks[from].order; }
  void solve();
  void solve(Flow Block::* flow);
  void solve_dirty();
  void start_block(int b);
  void finish_block(int b);
  void emit_block(int b);
  void emit_tree(int b);
  void emit_within(int b, List<int>& merges, int i);
  void emit_edge(int from, int bci);
  void emit_poll(int target_bci);
  void emit_end_of_block(int b);
  void emit_branch(int b);
  void emit_switch(int b);
  void emit_cases(int b, List<int>& keys, List<int>& targets, int from, int to, int key, int otherwise_bci);
  void condition();
  void instruction();
  void constant_at(int bci);
  void binary(int type, int o);
  void unary(int from, int o, int to);
  void shift(int type, int o);
  void divide(int type, bool remainder);
  void compare(int type, bool greater);
  void truncate(int o, int from, int to);
  void array_load(int type, int o, int shift, int offset);
  void array_store(int type, int o, int shift, int offset);
  void object_store();
  void field(bool is_static, bool is_put);
  void before_store(int address_local, int offset);
  void card_mark(int address_local, int offset);
  void invoke();
  void invoke_adapter();
  void invoke_linked(Method* callee, int parameters, int tos);
  void load_resolved_reference(int index);
  bool inline_call(Method* callee, int parameters);
  bool inline_unsafe(Method* callee);
  void memory_access(int tos, bool is_volatile, bool is_put, int object, int offset, const Value& value);
  void after_call(int parameters, int tos);
  void allocate();
  void allocate_array();
  void subtype(int klass_local, Klass* of);
  void check_cast(bool is_test);
  void monitor(bool enter);
  void return_value();
  void stack_op();

  // ---- small methods in their callers ----
  bool is_small(Method* callee, int most = max_inline_size);
  Method* declared_target(int vtable_index);
  void load_target(const Value& receiver, int vtable_index);
  bool inline_small(Method* callee, int parameters, int tos, int vtable_index, Klass* klass, Method* linked = nullptr);
  bool inline_access(Method* guard, int parameters, Method* linked);
  static bool is_direct_access(Method* guard, Method* target);
  Method* seen_access(ResolvedMethodEntry* entry);
  bool inline_method(Method* callee, int parameters, int vtable_index, Klass* klass);
  bool inline_arraycopy();
  Klass* seen_class(ResolvedMethodEntry* entry);
  Method* seen_target(ResolvedMethodEntry* entry, Klass* klass);
  void call_target(Method* callee, int parameters, int tos, int vtable_index);
  void inline_path(int bci, int bottom);
  bool inline_invoke();
  void implements_check(Bytecodes::Code c, ResolvedMethodEntry* entry, int receiver);
  void special_check(Bytecodes::Code c, ResolvedMethodEntry* entry, int receiver);
  void inline_return();
  void slow(int branch_op);
  int inline_local(int type) {
    if (_inline_used[type] == _inline_pool[type].length()) _inline_pool[type].add(new_local(type));
    return _inline_pool[type][_inline_used[type]++];
  }

  static int type_of(int tos) {
    switch (tos) {
      case ltos: return L;
      case ftos: return F;
      case dtos: return D;
      case atos: return A;
      default:   return I;
    }
  }
  bool fail(const char* why) { if (_failure == nullptr) _failure = why; return false; }
  bool failed() { return _failure != nullptr || (lists_short && !fail("out of memory")); }

 public:
  WasmCompiler(Method* method, WasmEntry* entry);
  ~WasmCompiler() {
    for (int i = 0; _blocks != nullptr && i < _block_count; i++) _blocks[i].~Block();
    os::free(_blocks);
  }
  bool compile();
  const char* failure() const { return _failure; }
};

WasmCompiler::WasmCompiler(Method* method, WasmEntry* entry)
  : _method(method), _pool(method->constants()), _cache(method->constants()->cache()), _entry(entry),
    _base(method->code_base()), _size(method->code_size()), _failure(nullptr), _raw(nullptr), _blocks(nullptr), _block_count(0),
    _thread(0), _sb(0), _depth(0), _available(0), _killed(0), _gen_use(0), _non_null(0),
    _dirty(0), _cleaned(0), _lengths(0), _lengths_killed(0), _lengths_use(0), _object_vars(0),
    _this_is_constant(!method->is_static()), _copies(WasmJITInline && !entry->no_copies), _bci(0), _next(0), _block(nullptr), _ended(false),
    _inline_depth(0), _inline_work(0), _inline_total(0), _inline_failed(false), _stored(false), _return_stored(false),
    _returns(0), _result(0), _result_type(T_VOID), _inline_constructor(false), _most_depth(0), _most_work(0), _linked(nullptr), _linked_bci(0), _inline_locals(nullptr) {
    for (int i = 0; i < type_count; i++) _temps_used[i] = 0;
}

int WasmCompiler::length_at(int bci) {
  return Bytecodes::length_for_code_at(code(bci), at(bci));
}

// The frame, and maybe the method if it is not known, are on the wasm stack.
void WasmCompiler::call_method(Method* callee) {
  if (callee != nullptr && callee == _method && _entry->bci == 0) {
    i32(callee);
    return call_own();
  }
  if (callee == nullptr) {
    int target = temp(I);
    tee(target);
    get(target);
  } else {
    i32(callee);
    i32(callee);
  }
  // Whatever is in the slot in this thread has this type.
  access(op_i32_load, in_bytes(Method::wasm_call_offset()));
  call_slot(sig_ii_i);
}

int WasmCompiler::label_depth(int label) {
  for (int i = 0; i < _labels.length(); i++) {
    if (_labels.last(i) == label) return i;
  }
  fail("no such label");
  return 0;
}

void WasmCompiler::load_stack_base() {
  get(0);
  access(op_i32_load, in_bytes(byte_offset_of(BytecodeInterpreter, _stack_base)));
  i32((_method->max_stack() + 2) * wordSize);
  op(op_i32_sub);
  set(_sb);
}

// ---- the expression stack ----

void WasmCompiler::push_value(Value v) {
  v.position = _depth;
  _depth += slots(v.type);
  _stack.add(v);
}

bool WasmCompiler::is_used(int local) {
  for (int i = 0; i < _stack.length(); i++) {
    if (_stack[i].kind == Value::local && _stack[i].index == local) return true;
  }
  return false;
}

void WasmCompiler::push(int type, bool non_null) {
  int& own = _stack_local[_depth * type_count + type];
  if (own == 0) own = new_local(type);
  int local = own;
  // A value from here may have moved down the stack.
  if (is_used(local)) local = new_local(type);
  set(local);
  push_local(type, local, non_null);
}

void WasmCompiler::push_local(int type, int index, bool non_null) {
  Value v = { (byte_t) type, Value::local, false, non_null, index, 0, 0 };
  push_value(v);
}

void WasmCompiler::push_constant(int type, int64_t bits) {
  Value v = { (byte_t) type, Value::constant, false, false, 0, 0, bits };
  push_value(v);
}

void WasmCompiler::push_memory(int type) {
  Value v = { (byte_t) type, Value::memory, true, false, 0, 0, 0 };
  push_value(v);
}

Value WasmCompiler::pop() {
  Value v = _stack.last();
  _stack.truncate(_stack.length() - 1);
  _depth = v.position;
  return v;
}

void WasmCompiler::use(const Value& v) {
  switch (v.kind) {
    case Value::local:
      get(v.index);
      break;
    case Value::memory:
      get(_sb);
      access(load_op[v.type], value_offset(v));
      break;
    case Value::constant:
      switch (v.type) {
        case I: case A: i32((int) v.bits); break;
        case L: i64(v.bits); break;
        case F: { int bits = (int) v.bits; op(op_f32_const); _code.bytes(&bits, 4); break; }
        case D: op(op_f64_const); _code.bytes(&v.bits, 8); break;
      }
      break;
  }
}

int WasmCompiler::in_local(const Value& v) {
  if (v.kind == Value::local) return v.index;
  int local = temp(v.type);
  use(v);
  set(local);
  return local;
}

void WasmCompiler::settle() {
  int moved = 0;
  for (int i = 0; i < _stack.length(); i++) {
    Value& v = _stack[i];
    int& own = _stack_local[v.position * type_count + v.type];
    if (own == 0) own = new_local(v.type);
    if (v.kind == Value::local && v.index == own) continue;
    use(v);
    moved++;
  }
  for (int i = _stack.length() - 1; moved > 0; i--) {
    Value& v = _stack[i];
    int own = _stack_local[v.position * type_count + v.type];
    if (v.kind == Value::local && v.index == own) continue;
    set(own);
    v.kind = Value::local;
    v.index = own;
    moved--;
  }
}

void WasmCompiler::write_stack(bool remember) {
  for (int i = 0; i < _stack.length(); i++) {
    Value& v = _stack[i];
    if (v.in_memory) continue;
    get(_sb);
    use(v);
    access(store_op[v.type], value_offset(v));
    if (remember) v.in_memory = true;
  }
}

// The frame as the interpreter would have it before this bytecode.
void WasmCompiler::write_state(int bci, bool remember) {
  write_stack(remember);
  write_variables(_dirty);
  if (remember) {
    _dirty = 0;
    _cleaned = ~(Vars) 0;
  }
  get(0);
  get(_sb);
  i32(stack_offset(_depth));
  op(op_i32_add);
  access(op_i32_store, in_bytes(byte_offset_of(BytecodeInterpreter, _stack)));
  get(0);
  i32(at(bci));
  access(op_i32_store, in_bytes(byte_offset_of(BytecodeInterpreter, _bcp)));
}

// Objects may have moved. The frame has their new addresses.
void WasmCompiler::after_safepoint() {
  for (int i = 0; i < _stack.length(); i++) {
    Value& v = _stack[i];
    if (v.type == A && v.kind == Value::local) v.kind = Value::memory;
  }
  forget_objects();
}

void WasmCompiler::reload() {
  for (int i = 0; i < _stack.length(); i++) {
    Value& v = _stack[i];
    if (v.type != A || v.kind != Value::local) continue;
    get(_sb);
    access(op_i32_load, value_offset(v));
    set(v.index);
  }
  load_variables(_available & _object_vars);
}

// ---- Java locals ----

int WasmCompiler::variable(int slot, int type) {
  int& id = _java_local[slot * type_count + type];
  if (id < 0) {
    id = _var_local.length();
    _var_local.add(new_local(type));
    _var_slot.add(slot);
    _var_type.add(type);
    _var_length.add(0);
    if (type == A) _object_vars |= bit(id);
  }
  return id;
}

void WasmCompiler::forget(int slot) {
  for (int t = 0; t < type_count; t++) {
    int id = _java_local[slot * type_count + t];
    if (id >= 0) {
      _available &= ~bit(id);
      _non_null &= ~bit(id);
      _killed |= bit(id);
      _lengths &= ~bit(id);
      _lengths_killed |= bit(id);
      _dirty &= ~bit(id);
      _cleaned |= bit(id);
    }
    if (slot > 0 && slots(t) == 2) {
      id = _java_local[(slot - 1) * type_count + t];
      if (id >= 0) {
        _available &= ~bit(id);
        _killed |= bit(id);
        _dirty &= ~bit(id);
        _cleaned |= bit(id);
      }
    }
  }
}

void WasmCompiler::forget_objects() {
  _available &= ~_object_vars;
  _killed |= _object_vars;
}

void WasmCompiler::load_variables(Vars vars) {
  for (int id = 0; vars != 0; id++, vars >>= 1) {
    if (!(vars & 1)) continue;
    get(0);
    access(load_op[_var_type[id]], local_offset(_var_slot[id], _var_type[id]));
    set(_var_local[id]);
  }
}

// To the frame.
void WasmCompiler::write_variables(Vars vars) {
  for (int id = 0; vars != 0; id++, vars >>= 1) {
    if (!(vars & 1)) continue;
    get(0);
    get(_var_local[id]);
    access(store_op[_var_type[id]], local_offset(_var_slot[id], _var_type[id]));
  }
}

// ---- lengths of arrays ----

// An array never changes its length, so that stays known for as long as a
// variable has the array, also when a collection moves it. For null it is 0,
// so that no index is within bounds.

// The variable that a value is in, or -1.
int WasmCompiler::array_variable(const Value& v) {
  if (v.kind != Value::local || v.type != A) return -1;
  for (int id = 0; id < _var_local.length() && id < max_tracked; id++) {
    if (_var_local[id] == v.index) return (_available & bit(id)) ? id : -1;
  }
  return -1;
}

int WasmCompiler::known_length(const Value& v) {
  int id = array_variable(v);
  return id >= 0 && (_lengths & bit(id)) ? _var_length[id] : -1;
}

// From the wasm stack to the local that has it.
void WasmCompiler::set_length(int id) {
  int& local = _var_length[id];
  if (local == 0) local = new_local(I);
  if (is_used(local)) {
    // On the expression stack is the length of an earlier array.
    int copy = new_local(I);
    get(local);
    set(copy);
    for (int i = 0; i < _stack.length(); i++) {
      if (_stack[i].kind == Value::local && _stack[i].index == local) _stack[i].index = copy;
    }
  }
  set(local);
}

// Of an array that is not null: a wasm local.
int WasmCompiler::array_length(const Value& v) {
  int length = known_length(v);
  if (length >= 0) return length;
  int id = array_variable(v);
  use(v);
  access(op_i32_load, arrayOopDesc::length_offset_in_bytes());
  // What is found out in an inlined method may be so on one path only.
  if (id < 0 || _inline_depth > 0) {
    int local = temp(I);
    set(local);
    return local;
  }
  if (!(_lengths_killed & bit(id))) _lengths_use |= bit(id);
  set_length(id);
  _lengths |= bit(id);
  return _var_length[id];
}

// Before a loop that needs them. Its variable may be null, or if a cast comes
// first no array at all; then nothing will use what this reads.
void WasmCompiler::load_lengths(Vars vars) {
  for (int id = 0; vars != 0; id++, vars >>= 1) {
    if (!(vars & 1)) continue;
    int object = _var_local[id];
    if (!(_available & bit(id))) {
      object = temp(A);
      get(0);
      access(op_i32_load, local_offset(_var_slot[id], A));
      set(object);
    }
    get(object);
    access(op_i32_load, arrayOopDesc::length_offset_in_bytes());
    i32(0);
    get(object);
    op(op_select);
    set_length(id);
  }
}

void WasmCompiler::load_local(int slot, int type) {
  if (_inline_depth > 0) return push_value((*_inline_locals)[slot]);
  int id = variable(slot, type);
  bool non_null = type == A && ((_non_null & bit(id)) != 0 || (slot == 0 && _this_is_constant));
  if (bit(id) == 0) {
    get(0);
    access(load_op[type], local_offset(slot, type));
    push(type, non_null);
    return;
  }
  if (!(_available & bit(id))) {
    if (!(_killed & bit(id))) _gen_use |= bit(id);
    // The local may still hold an older value that is on the stack.
    int local = _var_local[id];
    if (is_used(local)) {
      get(0);
      access(load_op[type], local_offset(slot, type));
      push(type, non_null);
      return;
    }
    load_variables(bit(id));
    _available |= bit(id);
  }
  push_local(type, _var_local[id], non_null);
}

void WasmCompiler::store_local(int slot, int type) {
  if (_inline_depth > 0) {
    Value v = pop();
    if (v.kind != Value::constant) {
      // Not where another value of the expression stack may go.
      use(v);
      v.kind = Value::local;
      v.index = inline_local(type);
      set(v.index);
    }
    (*_inline_locals)[slot] = v;
    return;
  }
  int id = variable(slot, type);
  int local = _var_local[id];
  Value v = pop();
  // Values that were loaded from it stay as they were.
  if (is_used(local)) {
    int copy = new_local(type);
    get(local);
    set(copy);
    for (int i = 0; i < _stack.length(); i++) {
      if (_stack[i].kind == Value::local && _stack[i].index == local) _stack[i].index = copy;
    }
  }
  use(v);
  set(local);
  forget(slot);
  if (slots(type) == 2) forget(slot + 1);
  _available |= bit(id);
  _dirty |= bit(id);
  if (bit(id) == 0) {
    get(0);
    get(local);
    access(store_op[type], local_offset(slot, type));
  }
  if (v.non_null) _non_null |= bit(id);
}

void WasmCompiler::increment(int slot, int by) {
  load_local(slot, I);
  pop_use();
  i32(by);
  op(op_i32_add);
  push(I);
  store_local(slot, I);
}

// ---- leaving ----

void WasmCompiler::leave(int bci, bool count) {
  if (_inline_depth > 0) return slow(op_br);
  write_state(bci, false);
  if (count) {
    i32(&_entry->exits);
    i32(&_entry->exits);
    access(op_i32_load, 0);
    i32(1);
    op(op_i32_add);
    access(op_i32_store, 0);
  }
  i32(WasmJit::resume);
  leave_function();
}

void WasmCompiler::null_check(int depth) {
  Value& v = peek(depth);
  if (v.non_null) return;
  use(v);
  op(op_i32_eqz);
  leave_if();
  is_not_null(depth);
}

void WasmCompiler::is_not_null(int depth) {
  Value& v = peek(depth);
  v.non_null = true;
  if (_inline_depth > 0) {
    // Only for the method: its caller may have passed null.
    for (int i = 0; v.kind == Value::local && i < _inline_locals->length(); i++) {
      Value& l = (*_inline_locals)[i];
      if (l.type == A && l.kind == Value::local && l.index == v.index) l.non_null = true;
    }
    return;
  }
  if (v.kind != Value::local) return;
  for (int i = 0; i < _stack.length(); i++) {
    if (_stack[i].kind == Value::local && _stack[i].index == v.index) _stack[i].non_null = true;
  }
  for (int id = 0; id < _var_local.length() && id < max_tracked; id++) {
    if (_var_local[id] == v.index && (_available & bit(id))) _non_null |= bit(id);
  }
}

// ---- control flow ---------------------------------------------------------

// Whether the interpreter has to execute this bytecode: because it is rare,
// or because the interpreter has not resolved what it refers to yet.
bool WasmCompiler::must_exit(int bci) {
  Bytecodes::Code c = code(bci);
  switch (c) {
    case Bytecodes::_athrow:
    case Bytecodes::_jsr:
    case Bytecodes::_jsr_w:
    case Bytecodes::_ret:
      return true;
    case Bytecodes::_ldc:
    case Bytecodes::_ldc_w:
    case Bytecodes::_ldc2_w: {
      if (raw(bci) == Bytecodes::_fast_aldc || raw(bci) == Bytecodes::_fast_aldc_w) {
        int index = raw(bci) == Bytecodes::_fast_aldc ? *at(bci + 1) : Bytes::get_native_u2(at(bci + 1));
        return _pool->resolved_reference_at(index) == nullptr;
      }
      constantTag tag = _pool->tag_at(c == Bytecodes::_ldc ? *at(bci + 1) : u2_at(bci + 1));
      return !(tag.is_int() || tag.is_float() || tag.is_long() || tag.is_double() || tag.is_klass());
    }
    case Bytecodes::_getstatic:
    case Bytecodes::_putstatic:
    case Bytecodes::_getfield:
    case Bytecodes::_putfield: {
      ResolvedFieldEntry* entry = _cache->resolved_field_entry_at(cache_index(bci));
      if (!entry->is_resolved(c)) return true;
      return (c == Bytecodes::_getstatic || c == Bytecodes::_putstatic) && !entry->field_holder()->is_initialized();
    }
    case Bytecodes::_invokevirtual:
    case Bytecodes::_invokespecial:
    case Bytecodes::_invokestatic:
    case Bytecodes::_invokeinterface: {
      ResolvedMethodEntry* entry = _cache->resolved_method_entry_at(cache_index(bci));
      if (raw(bci) == Bytecodes::_invokehandle) return !entry->is_resolved(Bytecodes::_invokehandle);
      if (is_virtual(c, entry)) return !entry->is_resolved(Bytecodes::_invokevirtual);
      if (c == Bytecodes::_invokespecial && _pool->pool_holder()->is_interface()) {
        // A.super.f(): never marked as resolved, so that the receiver is looked at each time. The
        // method is there after the first time, and special_check looks at the receiver.
        Method* method = entry->method();
        return method == nullptr || method->is_abstract();
      }
      if (!entry->is_resolved(c)) return true;
      return c == Bytecodes::_invokestatic && !entry->method()->method_holder()->is_initialized();
    }
    case Bytecodes::_invokedynamic:
      return !_cache->resolved_indy_entry_at(Bytes::get_native_u4(at(bci + 1)))->is_resolved();
    case Bytecodes::_new:
    case Bytecodes::_anewarray:
    case Bytecodes::_multianewarray: {
      int index = u2_at(bci + 1);
      if (!_pool->tag_at(index).is_klass()) return true;
      // The interpreter makes the array's class, which allocate_array needs for its quick way.
      if (c == Bytecodes::_anewarray) return _pool->resolved_klass_at(index)->array_klass_or_null() == nullptr;
      return c == Bytecodes::_new && !InstanceKlass::cast(_pool->resolved_klass_at(index))->is_initialized();
    }
    default:
      return false;
  }
}

static bool is_return(Bytecodes::Code c) { return c >= Bytecodes::_ireturn && c <= Bytecodes::_return; }
static bool is_switch(Bytecodes::Code c) { return c == Bytecodes::_tableswitch || c == Bytecodes::_lookupswitch; }
static bool is_goto(Bytecodes::Code c) { return c == Bytecodes::_goto || c == Bytecodes::_goto_w; }
static bool is_if(Bytecodes::Code c) {
  return (c >= Bytecodes::_ifeq && c <= Bytecodes::_if_acmpne) || c == Bytecodes::_ifnull || c == Bytecodes::_ifnonnull;
}

bool WasmCompiler::find_blocks() {
  _own_raw.fill(_size, 0);
  _raw = _own_raw.data();
  _leader.fill(_size + 1, 0);
  _exit.fill(_size, 0);
  _block_at.fill(_size + 1, -1);
  if (failed()) return false;
  for (int bci = 0; bci < _size; ) {
    _raw[bci] = *(volatile byte_t*) at(bci);
    if (raw(bci) == Bytecodes::_breakpoint) return fail("breakpoint");
    int length = length_at(bci);
    if (length <= 0) return fail("bad bytecode");
    bci += length;
  }
  _leader[place_of(_entry->bci)] = 1;
  for (int bci = 0; bci < _size; ) {
    int next = bci + length_at(bci);
    Bytecodes::Code c = code(bci);
    _exit[bci] = must_exit(bci);
    // A store to slot 0 is rare enough to be the end of `this` for good.
    int slot = -1;
    if (c == Bytecodes::_istore || c == Bytecodes::_fstore || c == Bytecodes::_astore ||
        c == Bytecodes::_lstore || c == Bytecodes::_dstore) slot = *at(bci + 1);
    if (c == Bytecodes::_wide) slot = u2_at(bci + 2);
    if (slot == 0 || c == Bytecodes::_istore_0 || c == Bytecodes::_lstore_0 || c == Bytecodes::_fstore_0 ||
        c == Bytecodes::_dstore_0 || c == Bytecodes::_astore_0) _this_is_constant = false;
    bool ends = true;
    if (is_if(c)) _leader[bci + s2(bci + 1)] = 1;
    else if (c == Bytecodes::_goto) _leader[bci + s2(bci + 1)] = 1;
    else if (c == Bytecodes::_goto_w) _leader[bci + s4(bci + 1)] = 1;
    else if (is_switch(c)) {
      int p = bci + 1 + (3 - (bci & 3));  // aligned from the start of the code
      _leader[bci + s4(p)] = 1;
      if (c == Bytecodes::_tableswitch) {
        int count = s4(p + 8) - s4(p + 4) + 1;
        for (int i = 0; i < count; i++) _leader[bci + s4(p + 12 + 4 * i)] = 1;
      } else {
        int count = s4(p + 4);
        for (int i = 0; i < count; i++) _leader[bci + s4(p + 12 + 8 * i)] = 1;
      }
    }
    else ends = is_return(c) || _exit[bci];
    if (ends) _leader[next] = 1;
    bci = next;
  }
  for (int bci = 0; bci < _size; bci++) _block_count += _leader[bci];
  if (_block_count > max_blocks) return fail("too many blocks");
  _blocks = (Block*) os::malloc(_block_count * sizeof(Block), mtCompiler);
  if (_blocks == nullptr) {
    lists_short = true;
    return fail("out of memory");
  }
  for (int i = 0; i < _block_count; i++) ::new (&_blocks[i]) Block();
  int b = -1;
  for (int bci = 0; bci < _size; bci++) {
    if (!_leader[bci]) continue;
    if (b >= 0) _blocks[b].end = bci;
    _blocks[++b].start = bci;
    _block_at[bci] = b;
  }
  if (b >= 0) _blocks[b].end = _size;
  for (int i = 0; i < _block_count; i++) find_successors(i);
  return !failed();
}

void WasmCompiler::add_successor(int b, int bci) {
  int to = _block_at[bci];
  Block& block = _blocks[b];
  for (int i = 0; i < block.successors.length(); i++) {
    if (block.successors[i] == to) return;
  }
  block.successors.add(to);
}

void WasmCompiler::find_successors(int b) {
  int bci = _blocks[b].start;
  while (true) {
    Bytecodes::Code c = code(bci);
    int next = bci + length_at(bci);
    if (_exit[bci] || is_return(c)) return;
    if (is_goto(c)) return add_successor(b, bci + (c == Bytecodes::_goto ? s2(bci + 1) : s4(bci + 1)));
    if (is_if(c)) {
      add_successor(b, bci + s2(bci + 1));
      return add_successor(b, next);
    }
    if (is_switch(c)) {
      int p = bci + 1 + (3 - (bci & 3));
      if (c == Bytecodes::_tableswitch) {
        int count = s4(p + 8) - s4(p + 4) + 1;
        for (int i = 0; i < count; i++) add_successor(b, bci + s4(p + 12 + 4 * i));
      } else {
        int count = s4(p + 4);
        for (int i = 0; i < count; i++) add_successor(b, bci + s4(p + 12 + 8 * i));
      }
      return add_successor(b, bci + s4(p));
    }
    if (next >= _blocks[b].end) {
      if (next < _size) add_successor(b, next);
      return;
    }
    bci = next;
  }
}

int WasmCompiler::intersect(int a, int b) {
  while (a != b) {
    while (_blocks[a].order > _blocks[b].order) a = _blocks[a].dominator;
    while (_blocks[b].order > _blocks[a].order) b = _blocks[b].dominator;
  }
  return a;
}

bool WasmCompiler::dominates(int a, int b) {
  while (_blocks[b].order > _blocks[a].order) b = _blocks[b].dominator;
  return a == b;
}

bool WasmCompiler::order_blocks() {
  int root = _block_at[place_of(_entry->bci)];
  List<int> path, position, post;
  List<byte_t> seen;
  seen.fill(_block_count, 0);
  path.add(root);
  position.add(0);
  seen[root] = 1;
  while (path.length() > 0 && !failed()) {
    int b = path.last();
    if (position.last() < _blocks[b].successors.length()) {
      int s = _blocks[b].successors[position.last()++];
      if (!seen[s]) {
        seen[s] = 1;
        path.add(s);
        position.add(0);
      }
    } else {
      post.add(b);
      path.truncate(path.length() - 1);
      position.truncate(position.length() - 1);
    }
  }
  for (int i = post.length() - 1; i >= 0; i--) {
    _blocks[post[i]].order = _order.length();
    _order.add(post[i]);
  }
  if (failed()) return false;
  // Dominators: Cooper, Harvey and Kennedy, "A Simple, Fast Dominance
  // Algorithm".
  _blocks[root].dominator = root;
  for (bool changed = true; changed; ) {
    changed = false;
    for (int i = 0; i < _order.length(); i++) {
      int b = _order[i];
      if (_blocks[b].dominator < 0) continue;
      for (int j = 0; j < _blocks[b].successors.length(); j++) {
        int s = _blocks[b].successors[j];
        if (s == root) continue;
        int d = _blocks[s].dominator < 0 ? b : intersect(b, _blocks[s].dominator);
        if (d != _blocks[s].dominator) {
          _blocks[s].dominator = d;
          changed = true;
        }
      }
    }
  }
  for (int i = 0; i < _order.length(); i++) {
    int b = _order[i];
    Block& block = _blocks[b];
    bool from_switch = false;
    for (int bci = block.start; bci < block.end; bci += length_at(bci)) from_switch = is_switch(code(bci));
    for (int j = 0; j < block.successors.length(); j++) {
      int s = block.successors[j];
      if (is_back(b, s)) {
        if (!dominates(s, b)) return fail("irreducible");
        _blocks[s].is_loop = true;
      } else {
        _blocks[s].forward++;
        if (from_switch || _blocks[s].forward > 1) _blocks[s].needs_label = true;
      }
    }
  }
  return true;
}

// Which variables are in their wasm locals at the start of each block.
void WasmCompiler::solve(Flow Block::* flow) {
  // Backward: those whose value in the frame will be loaded.
  for (bool changed = true; changed; ) {
    changed = false;
    for (int i = _order.length() - 1; i >= 0; i--) {
      Flow& b = _blocks[_order[i]].*flow;
      List<int>& successors = _blocks[_order[i]].successors;
      Vars live = 0;
      for (int j = 0; j < successors.length(); j++) live |= (_blocks[successors[j]].*flow).live;
      live = b.use | (live & ~b.kill & ~b.gen);
      if (live != b.live) {
        b.live = live;
        changed = true;
      }
    }
  }
  // Forward: those that each way there has loaded or stored. The way into a
  // loop loads what the loop will.
  for (int i = 0; i < _order.length(); i++) (_blocks[_order[i]].*flow).in = ~(Vars) 0;
  for (bool changed = true; changed; ) {
    changed = false;
    for (int i = 0; i < _order.length(); i++) {
      Flow& b = _blocks[_order[i]].*flow;
      if (i == 0) {
        if (b.in & ~b.live) {
          b.in &= b.live;
          changed = true;
        }
      }
      List<int>& successors = _blocks[_order[i]].successors;
      Vars out = (b.in & ~b.kill) | b.gen;
      b.out = out;
      for (int j = 0; j < successors.length(); j++) {
        Flow& s = _blocks[successors[j]].*flow;
        Vars in = out;
        if (_blocks[successors[j]].is_loop && !is_back(_order[i], successors[j])) in |= s.live;
        in &= s.in;
        if (in != s.in) {
          s.in = in;
          changed = true;
        }
      }
    }
  }
}

// Which of them may be newer than the frame. One that is not is just written
// once more than it has to be.
void WasmCompiler::solve_dirty() {
  for (bool changed = true; changed; ) {
    changed = false;
    for (int i = 0; i < _order.length(); i++) {
      Block& b = _blocks[_order[i]];
      Vars out = (b.dirty & ~b.cleaned) | b.written;
      for (int j = 0; j < b.successors.length(); j++) {
        Block& s = _blocks[b.successors[j]];
        Vars dirty = s.dirty | (out & s.vars.in);
        if (dirty != s.dirty) {
          s.dirty = dirty;
          changed = true;
        }
      }
    }
  }
}

void WasmCompiler::solve() {
  solve(&Block::vars);
  solve(&Block::lengths);
  solve_dirty();
}

// ---- blocks ----

void WasmCompiler::start_block(int b) {
  _block = &_blocks[b];
  _stack.clear();
  _depth = 0;
  for (int i = 0; i < _block->stack.length(); i++) {
    Value v = _block->stack[i];
    int& own = _stack_local[v.position * type_count + v.type];
    if (own == 0) own = new_local(v.type);
    push_local(v.type, own, false);
  }
  _available = _block->vars.in;
  _lengths = _block->lengths.in;
  _dirty = _block->dirty;
  _killed = _gen_use = _non_null = _cleaned = _lengths_killed = _lengths_use = 0;
  _ended = false;
}

void WasmCompiler::emit_block(int b) {
  Block& block = _blocks[b];
  for (_bci = block.start; _bci < block.end && !_ended && !failed(); _bci = _next) {
    _next = _bci + length_at(_bci);
    for (int i = 0; i < type_count; i++) _temps_used[i] = 0;
    Bytecodes::Code c = code(_bci);
    if (_exit[_bci]) {
      leave(_bci, c != Bytecodes::_athrow);
      _ended = true;
    } else if (is_goto(c) || is_if(c) || is_switch(c)) {
      return;  // emit_end_of_block has these
    } else {
      instruction();
    }
  }
}

// The types that a block leaves on the stack, for those after it.
void WasmCompiler::finish_block(int b) {
  Block& block = _blocks[b];
  block.vars.gen = _available;
  block.vars.kill = _killed;
  block.vars.use = _gen_use;
  block.lengths.gen = _lengths;
  block.lengths.kill = _lengths_killed;
  block.lengths.use = _lengths_use;
  block.written = _dirty;
  block.cleaned = _cleaned;
  if (_ended) return;
  // What the branch at the end takes.
  if (_bci < block.end) {
    Bytecodes::Code c = code(_bci);
    if (is_if(c)) {
      pop();
      if (c >= Bytecodes::_if_icmpeq && c <= Bytecodes::_if_acmpne) pop();
    } else if (is_switch(c)) {
      pop();
    }
  }
  for (int i = 0; i < block.successors.length(); i++) {
    Block& s = _blocks[block.successors[i]];
    if (s.has_stack) continue;
    s.has_stack = true;
    for (int j = 0; j < _stack.length(); j++) s.stack.add(_stack[j]);
  }
}

// From WebAssembly's structured control flow back to front: a block's code,
// then, each behind a label, the blocks it dominates that are reached in
// more than one way. The others are written where the branch to them is.
// See Ramsey, "Beyond Relooper" (2022).
void WasmCompiler::emit_tree(int b) {
  Block& block = _blocks[b];
  if (block.is_loop) {
    op(op_loop);
    op(0x40);
    _labels.add(~b);
  }
  List<int> merges;  // in order
  for (int i = block.order + 1; i < _order.length(); i++) {
    Block& other = _blocks[_order[i]];
    if (other.dominator == b && other.needs_label) merges.add(_order[i]);
  }
  emit_within(b, merges, merges.length() - 1);
  if (block.is_loop) {
    op(op_unreachable);
    end();
  }
}

void WasmCompiler::emit_within(int b, List<int>& merges, int i) {
  if (failed()) return;
  if (i < 0) {
    start_block(b);
    emit_block(b);
    if (!_ended) emit_end_of_block(b);
    return;
  }
  op(op_block);
  op(0x40);
  _labels.add(merges[i]);
  emit_within(b, merges, i - 1);
  op(op_unreachable);
  end();
  emit_tree(merges[i]);
}

void WasmCompiler::emit_poll(int target_bci) {
  get(_thread);
  access(op_i32_load, in_bytes(JavaThread::polling_word_offset()));
  i32((int) SafepointMechanism::poll_bit());
  op(op_i32_and);
  begin(op_if);
  write_state(target_bci, false);
  get(0);
  i32(_entry);
  call(help_safepoint);
  int result = temp(I);
  tee(result);
  begin(op_if);
  get(result);
  i32(1);
  op(op_i32_and);  // WasmJit::exception or resume
  leave_function();
  end();
  reload();
  end();
}

// Goes to a block. The stack is settled, and stays so for the other branch.
void WasmCompiler::emit_edge(int from, int bci) {
  int to = _block_at[bci];
  Block& target = _blocks[to];
  write_variables(_dirty & ~target.dirty);
  _dirty &= target.dirty;
  if (is_back(from, to)) emit_poll(bci);
  // None, except on the way into a loop.
  load_variables(target.vars.in & ~_available);
  _available |= target.vars.in;
  load_lengths(target.lengths.in & ~_lengths);
  if (is_back(from, to)) return branch(op_br, ~to);
  if (target.needs_label) branch(op_br, to);
  else emit_tree(to);
}

void WasmCompiler::emit_end_of_block(int b) {
  if (failed()) return;  // _bci may be anywhere
  Block& block = _blocks[b];
  if (_bci >= block.end) {
    settle();
    return emit_edge(b, block.end);
  }
  Bytecodes::Code c = code(_bci);
  if (is_goto(c)) {
    settle();
    return emit_edge(b, _bci + (c == Bytecodes::_goto ? s2(_bci + 1) : s4(_bci + 1)));
  }
  if (is_switch(c)) return emit_switch(b);
  emit_branch(b);
}

// The condition of the branch at _bci, on the wasm stack.
void WasmCompiler::condition() {
  Bytecodes::Code c = code(_bci);
  static const byte_t int_ops[] = { op_i32_eq, op_i32_ne, op_i32_lt_s, op_i32_ge_s, op_i32_gt_s, op_i32_le_s };
  if (c == Bytecodes::_ifnull || c == Bytecodes::_ifnonnull) {
    pop_use();
    op(op_i32_eqz);
    if (c == Bytecodes::_ifnonnull) op(op_i32_eqz);
  } else if (c >= Bytecodes::_if_icmpeq) {
    Value right = pop(), left = pop();
    use(left);
    use(right);
    op(c >= Bytecodes::_if_acmpeq ? int_ops[c - Bytecodes::_if_acmpeq] : int_ops[c - Bytecodes::_if_icmpeq]);
  } else {
    pop_use();
    if (c == Bytecodes::_ifeq) {
      op(op_i32_eqz);
    } else if (c == Bytecodes::_ifne) {
      op(op_i32_eqz);
      op(op_i32_eqz);
    } else {
      i32(0);
      op(int_ops[c - Bytecodes::_ifeq]);
    }
  }
}

void WasmCompiler::emit_branch(int b) {
  int taken = _bci + s2(_bci + 1), next = _next;
  condition();
  settle();
  if (taken == next) {
    op(op_drop);
    return emit_edge(b, taken);
  }
  // Both branches start from the same state.
  Vars available = _available, lengths = _lengths, dirty = _dirty;
  int depth = _depth;
  List<Value> stack;
  stack.add_all(_stack);
  begin(op_if);
  emit_edge(b, taken);
  _available = available;
  _lengths = lengths;
  _dirty = dirty;
  _depth = depth;
  _stack.clear();
  _stack.add_all(stack);
  otherwise();
  emit_edge(b, next);
  end();
}

void WasmCompiler::emit_switch(int b) {
  Bytecodes::Code c = code(_bci);
  int p = _bci + 1 + (3 - (_bci & 3));
  int otherwise_bci = _bci + s4(p);
  Block& block = _blocks[b];
  // One poll, and one load of variables, for all targets.
  bool polls = false;
  Vars wanted = 0, lengths = 0, dirty = ~(Vars) 0;
  for (int i = 0; i < block.successors.length(); i++) {
    int s = block.successors[i];
    if (is_back(b, s)) polls = true;
    wanted |= _blocks[s].vars.in;
    lengths |= _blocks[s].lengths.in;
    dirty &= _blocks[s].dirty;
  }
  if (polls) emit_poll(_bci);
  int key = temp(I);
  pop_use();
  set(key);
  settle();
  write_variables(_dirty & ~dirty);
  load_variables(wanted & ~_available);
  _available |= wanted;
  load_lengths(lengths & ~_lengths);
  List<int> keys, targets;
  if (c == Bytecodes::_tableswitch) {
    int low = s4(p + 4), high = s4(p + 8);
    for (int i = 0; i <= high - low; i++) {
      keys.add(low + i);
      targets.add(_bci + s4(p + 12 + 4 * i));
    }
  } else {
    int count = s4(p + 4);
    for (int i = 0; i < count; i++) {
      keys.add(s4(p + 8 + 8 * i));
      targets.add(_bci + s4(p + 12 + 8 * i));
    }
  }
  emit_cases(b, keys, targets, 0, keys.length(), key, otherwise_bci);
}

void WasmCompiler::emit_cases(int b, List<int>& keys, List<int>& targets, int from, int to, int key, int otherwise_bci) {
  #define LABEL(bci) (is_back(b, _block_at[bci]) ? ~_block_at[bci] : _block_at[bci])
  int count = to - from;
  int64_t span = count == 0 ? 0 : (int64_t) keys[to - 1] - keys[from] + 1;
  if (count >= 4 && span <= 3 * (int64_t) count + 8) {
    get(key);
    i32(keys[from]);
    op(op_i32_sub);
    op_index(op_br_table, (int) span);
    int next = from;
    for (int64_t i = 0; i < span; i++) {
      int bci = otherwise_bci;
      if (keys[next] == keys[from] + i) bci = targets[next++];
      _code.unsigned_leb(label_depth(LABEL(bci)));
    }
    _code.unsigned_leb(label_depth(LABEL(otherwise_bci)));
  } else if (count <= 4) {
    for (int i = from; i < to; i++) {
      get(key);
      i32(keys[i]);
      op(op_i32_eq);
      branch(op_br_if, LABEL(targets[i]));
    }
    branch(op_br, LABEL(otherwise_bci));
  } else {
    int middle = from + count / 2;
    get(key);
    i32(keys[middle]);
    op(op_i32_lt_s);
    begin(op_if);
    emit_cases(b, keys, targets, from, middle, key, otherwise_bci);
    otherwise();
    emit_cases(b, keys, targets, middle, to, key, otherwise_bci);
    end();
  }
  #undef LABEL
}

// ---- instructions ---------------------------------------------------------

void WasmCompiler::binary(int type, int o) {
  Value right = pop(), left = pop();
  use(left);
  use(right);
  op(o);
  push(type);
}

void WasmCompiler::unary(int from, int o, int to) {
  pop_use();
  op(o);
  push(to);
}

void WasmCompiler::shift(int type, int o) {
  Value count = pop(), value = pop();
  use(value);
  use(count);
  if (type == L) op(op_i64_extend_u);
  op(o);
  push(type);
}

void WasmCompiler::divide(int type, bool remainder) {
  Value& divisor = peek(0);
  bool known = divisor.kind == Value::constant && divisor.bits != 0 && divisor.bits != -1;
  int b = known ? 0 : in_local(divisor);
  if (!known) {
    get(b);
    op(type == L ? op_i64_eqz : op_i32_eqz);
    leave_if();
  }
  Value right = pop(), left = pop();
  if (known) {
    use(left);
    use(right);
    op(type == L ? (remainder ? op_i64_rem_s : op_i64_div_s) : (remainder ? op_i32_rem_s : op_i32_div_s));
  } else if (remainder) {
    use(left);
    get(b);
    op(type == L ? op_i64_rem_s : op_i32_rem_s);
  } else {
    // The smallest value divided by -1 would trap.
    get(b);
    if (type == L) i64(-1); else i32(-1);
    op(type == L ? op_i64_eq : op_i32_eq);
    begin(op_if, wasm_type[type]);
    if (type == L) i64(0); else i32(0);
    use(left);
    op(type == L ? op_i64_sub : op_i32_sub);
    otherwise();
    use(left);
    get(b);
    op(type == L ? op_i64_div_s : op_i32_div_s);
    end();
  }
  push(type);
}

// lcmp, and the others with the result for NaN.
void WasmCompiler::compare(int type, bool greater) {
  static const byte_t ops[][6] = {  // eq ne lt ge gt le
    { op_i64_eq, op_i64_ne, op_i64_lt_s, op_i64_ge_s, op_i64_gt_s, op_i64_le_s },
    { op_f32_eq, op_f32_ne, op_f32_lt, op_f32_ge, op_f32_gt, op_f32_le },
    { op_f64_eq, op_f64_ne, op_f64_lt, op_f64_ge, op_f64_gt, op_f64_le }
  };
  enum { eq, ne, lt, ge, gt, le };
  const byte_t* o = ops[type - L];
  Value right = pop(), left = pop();
  int l = in_local(left), r = in_local(right);
  #define COMPARE(x) get(l); get(r); op(o[x]);
  // greater than: 1, or for NaN with `greater`
  if (type != L && greater) { COMPARE(le); op(op_i32_eqz); } else { COMPARE(gt); }
  // less than: 1, or for NaN without
  if (type != L && !greater) { COMPARE(ge); op(op_i32_eqz); } else { COMPARE(lt); }
  #undef COMPARE
  op(op_i32_sub);
  push(I);
}

void WasmCompiler::truncate(int o, int from, int to) {
  pop_use();
  op(op_prefix);  // saturating, and 0 for NaN, as in Java
  op(o);
  push(to);
}

// ---- arrays ----

void WasmCompiler::check_index(int depth, int index) {
  int length = known_length(peek(depth));
  if (length < 0) {
    null_check(depth);
    length = array_length(peek(depth));
  }
  get(index);
  get(length);
  op(op_i32_ge_u);
  leave_if();
  is_not_null(depth);
}

void WasmCompiler::array_load(int type, int o, int shift, int offset) {
  int index = in_local(peek(0));
  int array = in_local(peek(1));
  check_index(1, index);
  pop();
  pop();
  get(array);
  get(index);
  if (shift > 0) {
    i32(shift);
    op(op_i32_shl);
  }
  op(op_i32_add);
  access(o, offset, shift);
  push(type);
}

void WasmCompiler::array_store(int type, int o, int shift, int offset) {
  int index = in_local(peek(1));
  int array = in_local(peek(2));
  check_index(2, index);
  Value value = pop();
  pop();
  pop();
  get(array);
  get(index);
  if (shift > 0) {
    i32(shift);
    op(op_i32_shl);
  }
  op(op_i32_add);
  use(value);
  if (o == op_i32_store8 && !(value.kind == Value::constant && (value.bits & ~1) == 0)) {
    // A boolean array takes the lowest bit only.
    i32(1);
    i32(-1);
    get(array);
    access(op_i32_load, oopDesc::klass_offset_in_bytes());
    i32(Universe::boolArrayKlass());
    op(op_i32_eq);
    op(op_select);
    op(op_i32_and);
  }
  access(o, offset, shift);
}

// The barriers of the collector around a store of a reference. Those of the serial and the parallel one are a card, whose table stays where it is.
// G1 wants to know what was there while it marks, and changes the table under way, for each thread when that one is at a safepoint poll.
void WasmCompiler::before_store(int address_local, int offset) {
#if INCLUDE_G1GC
  if (!UseG1GC) return;
  get(_thread);
  access(op_i32_load8_u, in_bytes(G1ThreadLocalData::satb_mark_queue_active_offset()), 0);
  begin(op_if);
  get(address_local);
  i32(offset);
  op(op_i32_add);
  i32(0);
  call(help_before_store);
  op(op_drop);
  end();
#endif
}

void WasmCompiler::card_mark(int address_local, int offset) {
  get(address_local);
  if (offset != 0) {
    i32(offset);
    op(op_i32_add);
  }
  i32((int) CardTable::card_shift());
  op(op_i32_shr_u);
#if INCLUDE_G1GC
  if (UseG1GC) {
    int card = temp(I);
    get(_thread);
    access(op_i32_load, in_bytes(G1ThreadLocalData::card_table_base_offset()));
    op(op_i32_add);
    tee(card);
    access(op_i32_load8_u, 0, 0);
    i32(CardTable::clean_card_val());
    op(op_i32_eq);
    begin(op_if);
    get(card);
    i32(CardTable::dirty_card_val());
    access(op_i32_store8, 0, 0);
    end();
    return;
  }
#endif
  i32((void*) CardTableBarrierSet::barrier_set()->card_table_base_const());
  op(op_i32_add);
  i32(CardTable::dirty_card_val());
  access(op_i32_store8, 0, 0);
}

void WasmCompiler::object_store() {
  int value = in_local(peek(0));
  int index = in_local(peek(1));
  int array = in_local(peek(2));
  check_index(2, index);
  if (!(peek(0).kind == Value::constant)) {
    int element = temp(I), klass = temp(I);
    begin(op_block);
    get(value);
    op(op_i32_eqz);
    op_index(op_br_if, 0);
    get(array);
    access(op_i32_load, oopDesc::klass_offset_in_bytes());
    access(op_i32_load, in_bytes(ObjArrayKlass::element_klass_offset()));
    tee(element);
    get(value);
    access(op_i32_load, oopDesc::klass_offset_in_bytes());
    tee(klass);
    op(op_i32_eq);
    op_index(op_br_if, 0);
    get(klass);
    get(element);
    access(op_i32_load, in_bytes(Klass::super_check_offset_offset()));
    op(op_i32_add);
    access(op_i32_load, 0);
    get(element);
    op(op_i32_eq);
    op_index(op_br_if, 0);
    get(klass);
    get(element);
    call(help_is_subtype);
    op_index(op_br_if, 0);
    leave(_bci);
    end();
  }
  pop();
  pop();
  pop();
  int address = temp(I);
  get(array);
  get(index);
  i32(2);
  op(op_i32_shl);
  op(op_i32_add);
  set(address);
  before_store(address, objArrayOopDesc::base_offset_in_bytes());
  get(address);
  get(value);
  access(op_i32_store, objArrayOopDesc::base_offset_in_bytes());
  card_mark(address, objArrayOopDesc::base_offset_in_bytes());
}

// ---- fields ----

void WasmCompiler::field(bool is_static, bool is_put) {
  ResolvedFieldEntry* entry = _cache->resolved_field_entry_at(cache_index(_bci));
  int tos = entry->tos_state();
  int offset = entry->field_offset();
  bool is_volatile = entry->is_volatile();
  if (!is_static) null_check(is_put ? 1 : 0);
  Value value = {};
  if (is_put) value = pop();
  int object;
  if (is_static) {
    object = temp(A);
    i32(entry->field_holder());
    access(op_i32_load, in_bytes(Klass::java_mirror_offset()));
    access(op_i32_load, 0);
    set(object);
  } else {
    object = in_local(pop());
  }
  memory_access(tos, is_volatile, is_put, object, offset, value);
}

// Reads a value, or writes one, at an offset from a local.
void WasmCompiler::memory_access(int tos, bool is_volatile, bool is_put, int object, int offset, const Value& value) {
  int type = type_of(tos);
  static const byte_t loads[]  = { op_i32_load8_s, op_i32_load8_s, op_i32_load16_u, op_i32_load16_s, op_i32_load,
                                   op_i64_load, op_f32_load, op_f64_load, op_i32_load };
  static const byte_t stores[] = { op_i32_store8, op_i32_store8, op_i32_store16, op_i32_store16, op_i32_store,
                                   op_i64_store, op_f32_store, op_f64_store, op_i32_store };
  static const byte_t aligns[] = { 0, 0, 1, 1, 2, 3, 2, 3, 2 };
  int align = aligns[tos];
  if (!is_put) {
    get(object);
    if (!is_volatile) {
      access(loads[tos], offset, align);
    } else if (type == L || type == D) {
      atomic(0x11, offset, 3);
      if (type == D) op(op_f64_from_bits);
    } else {
      atomic(align == 0 ? 0x12 : align == 1 ? 0x13 : 0x10, offset, align);
      if (align == 0) op(op_i32_extend8);
      if (tos == stos) op(op_i32_extend16);
      if (type == F) op(op_f32_from_bits);
    }
    push(type);
    return;
  }
  if (type == A) before_store(object, offset);
  get(object);
  use(value);
  if (tos == ztos) {
    i32(1);
    op(op_i32_and);
  }
  if (!is_volatile) {
    access(stores[tos], offset, align);
  } else if (type == L || type == D) {
    if (type == D) op(op_i64_from_f64);
    atomic(0x18, offset, 3);
  } else {
    if (type == F) op(op_i32_from_f32);
    atomic(align == 0 ? 0x19 : align == 1 ? 0x1a : 0x17, offset, align);
  }
  if (type == A) card_mark(object, offset);
}

// ---- calls ----

// The call's result is on the wasm stack, and its arguments still on the compiler's.
void WasmCompiler::check_call(int parameters, int tos) {
  begin(op_if);
  get(0);
  i32(_next << 16 | (_depth - parameters + (tos == vtos ? 0 : slots(type_of(tos)))));
  call(help_after_call);
  leave_function();
  end();
}

void WasmCompiler::after_call(int parameters, int tos) {
  while (parameters > 0) parameters -= slots(pop().type);
  after_safepoint();
  if (tos != vtos) push_memory(type_of(tos));
}

// Unsafe's methods that access memory. The address is that of an object and an
// offset, or of no object and the whole address.
bool WasmCompiler::inline_unsafe(Method* callee) {
  int tos;
  bool is_put = false, is_volatile = false;
  // What is done to the value: 0 for nothing, else the opcodes for an int's.
  enum { none = 0, exchange_if = 0x48, exchange = 0x41, add = 0x1e };
  int change = none;
  bool gives_old = false;
  switch (callee->intrinsic_id()) {
    #define ACCESS(name, state)                                                                    \
      case vmIntrinsics::_get##name:           tos = state; break;                                 \
      case vmIntrinsics::_put##name:           tos = state; is_put = true; break;                  \
      case vmIntrinsics::_get##name##Opaque:                                                       \
      case vmIntrinsics::_get##name##Acquire:                                                      \
      case vmIntrinsics::_get##name##Volatile: tos = state; is_volatile = true; break;             \
      case vmIntrinsics::_put##name##Opaque:                                                       \
      case vmIntrinsics::_put##name##Release:                                                      \
      case vmIntrinsics::_put##name##Volatile: tos = state; is_volatile = is_put = true; break;
    ACCESS(Boolean, ztos)
    ACCESS(Byte, btos)
    ACCESS(Char, ctos)
    ACCESS(Short, stos)
    ACCESS(Int, itos)
    ACCESS(Long, ltos)
    ACCESS(Float, ftos)
    ACCESS(Double, dtos)
    ACCESS(Reference, atos)
    #undef ACCESS
    #define UNALIGNED(name, state)                                                                 \
      case vmIntrinsics::_get##name##Unaligned: tos = state; break;                                \
      case vmIntrinsics::_put##name##Unaligned: tos = state; is_put = true; break;
    UNALIGNED(Char, ctos)
    UNALIGNED(Short, stos)
    UNALIGNED(Int, itos)
    UNALIGNED(Long, ltos)
    #undef UNALIGNED
    #define CHANGE(name, state)                                                                    \
      case vmIntrinsics::_compareAndSet##name:                                                     \
      case vmIntrinsics::_weakCompareAndSet##name:                                                 \
      case vmIntrinsics::_weakCompareAndSet##name##Plain:                                          \
      case vmIntrinsics::_weakCompareAndSet##name##Acquire:                                        \
      case vmIntrinsics::_weakCompareAndSet##name##Release:                                        \
        tos = state; change = exchange_if; break;                                                  \
      case vmIntrinsics::_compareAndExchange##name:                                                \
      case vmIntrinsics::_compareAndExchange##name##Acquire:                                       \
      case vmIntrinsics::_compareAndExchange##name##Release:                                       \
        tos = state; change = exchange_if; gives_old = true; break;                                \
      case vmIntrinsics::_getAndSet##name:                                                         \
        tos = state; change = exchange; gives_old = true; break;
    CHANGE(Int, itos)
    CHANGE(Long, ltos)
    CHANGE(Reference, atos)
    #undef CHANGE
    case vmIntrinsics::_getAndAddInt:  tos = itos; change = add; gives_old = true; break;
    case vmIntrinsics::_getAndAddLong: tos = ltos; change = add; gives_old = true; break;
    case vmIntrinsics::_loadFence:
    case vmIntrinsics::_storeFence:
    case vmIntrinsics::_storeStoreFence:
    case vmIntrinsics::_fullFence:
      pop();
      if (callee->intrinsic_id() == vmIntrinsics::_fullFence || wasm_orders_weakly) fence();
      return true;
    default:
      return false;
  }
  // This would have to make the byte 0 or 1.
  if (tos == ztos && !is_put) return false;
  int type = type_of(tos);
  const int above = (is_put || change != none ? 1 : 0) + (change == exchange_if ? 1 : 0);
  int address = temp(I);
  use(peek(above + 1));
  use(peek(above));
  op(op_i32_wrap);
  op(op_i32_add);
  set(address);
  const int size = tos == ztos || tos == btos ? 1 : tos == ctos || tos == stos ? 2 : slots(type) * wordSize;
  if ((is_volatile || change != none) && size > 1) {
    // WebAssembly's atomic instructions trap there. The native method says so with an exception.
    get(address);
    i32(size - 1);
    op(op_i32_and);
    leave_if();
  }
  Value value = {}, expected = {};
  if (is_put || change != none) value = pop();
  if (change == exchange_if) expected = pop();
  for (int i = 0; i < 3; i++) pop();
  // In a method that is being inlined: nothing that follows may begin again.
  if (is_put || change != none) _stored = true;
  if (change == none) {
    memory_access(tos, is_volatile, is_put, address, 0, value);
    return true;
  }
  if (type == A) before_store(address, 0);
  // The opcode for a long is one more.
  int operation = change + (type == L ? 1 : 0), align = type == L ? 3 : 2;
  if (change != exchange_if) {
    int old = temp(type);
    get(address);
    use(value);
    atomic(operation, 0, align);
    set(old);
    if (type == A) card_mark(address, 0);
    get(old);
    push(type);
    return true;
  }
  int before = temp(type), old = temp(type);
  use(expected);
  set(before);
  get(address);
  get(before);
  use(value);
  atomic(operation, 0, align);
  set(old);
  if (type == A) card_mark(address, 0);
  get(old);
  if (gives_old) {
    push(type);
  } else {
    get(before);
    op(type == L ? op_i64_eq : op_i32_eq);
    push(I);
  }
  return true;
}

bool WasmCompiler::inline_arraycopy() {
  Method* callee = _cache->resolved_method_entry_at(cache_index(_bci))->method();
  if (_inline_depth == 0) begin(op_block);
  for (int i = 4; i >= 0; i--) use(peek(i));
  call(help_arraycopy);
  if (_inline_depth > 0) {
    op(op_i32_eqz);
    slow(op_br_if);
    _stored = true;
  } else {
    op_index(op_br_if, 0);
    write_state(_bci, false);
    call_target(callee, 5, vtos, -1);
    reload();
    end();
  }
  for (int i = 0; i < 5; i++) pop();
  return true;
}

// What is not worth a call. Null checks are done.
bool WasmCompiler::inline_call(Method* callee, int parameters) {
  switch (callee->intrinsic_id()) {
    case vmIntrinsics::_dsqrt:
    case vmIntrinsics::_dsqrt_strict: unary(D, op_f64_sqrt, D); return true;
    case vmIntrinsics::_dabs:         unary(D, op_f64_abs, D); return true;
    case vmIntrinsics::_floatToRawIntBits:   unary(F, op_i32_from_f32, I); return true;
    case vmIntrinsics::_intBitsToFloat:      unary(I, op_f32_from_bits, F); return true;
    case vmIntrinsics::_doubleToRawLongBits: unary(D, op_i64_from_f64, L); return true;
    case vmIntrinsics::_longBitsToDouble:    unary(L, op_f64_from_bits, D); return true;
    case vmIntrinsics::_fabs:                unary(F, 0x8b, F); return true;
    case vmIntrinsics::_ceil:                unary(D, 0x9b, D); return true;
    case vmIntrinsics::_floor:               unary(D, 0x9c, D); return true;
    case vmIntrinsics::_rint:                unary(D, 0x9e, D); return true;
    case vmIntrinsics::_fmaF:
    case vmIntrinsics::_fmaD: {
      bool is_float = callee->intrinsic_id() == vmIntrinsics::_fmaF;
      Value c = pop(), b = pop(), a = pop();
      use(a);
      use(b);
      use(c);
      call(is_float ? help_fmaF : help_fmaD);
      push(is_float ? F : D);
      return true;
    }
    case vmIntrinsics::_numberOfLeadingZeros_i:  unary(I, 0x67, I); return true;
    case vmIntrinsics::_numberOfTrailingZeros_i: unary(I, 0x68, I); return true;
    case vmIntrinsics::_bitCount_i:              unary(I, 0x69, I); return true;
    case vmIntrinsics::_numberOfLeadingZeros_l:  pop_use(); op(0x79); op(op_i32_wrap); push(I); return true;
    case vmIntrinsics::_numberOfTrailingZeros_l: pop_use(); op(0x7a); op(op_i32_wrap); push(I); return true;
    case vmIntrinsics::_bitCount_l:              pop_use(); op(0x7b); op(op_i32_wrap); push(I); return true;
    case vmIntrinsics::_getClass:
      pop_use();
      access(op_i32_load, oopDesc::klass_offset_in_bytes());
      access(op_i32_load, in_bytes(Klass::java_mirror_offset()));
      access(op_i32_load, 0);
      push(A, true);
      return true;
    case vmIntrinsics::_currentThread:
      get(_thread);
      access(op_i32_load, in_bytes(JavaThread::vthread_offset()));
      access(op_i32_load, 0);
      push(A, true);
      return true;
    default: break;
  }
  if (callee->intrinsic_id() == vmIntrinsics::_arraycopy) return inline_arraycopy();
  if (inline_unsafe(callee)) return true;
  if (callee->is_native() || callee->is_abstract() || callee->is_synchronized()) return false;
  address code = callee->code_base();
  if (callee->is_object_initializer() && callee->method_holder()->super() == nullptr) {
    // Object's constructor registers objects that have a finalizer.
    use(peek(0));
    access(op_i32_load, oopDesc::klass_offset_in_bytes());
    access(op_i32_load8_u, in_bytes(Klass::misc_flags_offset()), 0);
    i32(KlassFlags::_misc_has_finalizer);
    op(op_i32_and);
    leave_if();
    pop();
    return true;
  }
  if (callee->code_size() == 1 && *code == Bytecodes::_return) {
    while (parameters > 0) parameters -= slots(pop().type);
    return true;
  }
  // return this.field
  if (!callee->is_static() && parameters == 1 && callee->code_size() == 5) {
    Bytecodes::Code first = Bytecodes::java_code((Bytecodes::Code) code[0]);
    Bytecodes::Code second = Bytecodes::java_code((Bytecodes::Code) code[1]);
    Bytecodes::Code third = (Bytecodes::Code) code[4];
    if (first == Bytecodes::_aload_0 && second == Bytecodes::_getfield && is_return(third) &&
        third != Bytecodes::_return) {
      ResolvedFieldEntry* entry =
        callee->constants()->cache()->resolved_field_entry_at(Bytes::get_native_u2(code + 2));
      int tos = entry->tos_state();
      if (!entry->is_resolved(Bytecodes::_getfield) || entry->is_volatile()) return false;
      if (as_TosState(callee->result_type()) != tos) return false;
      static const byte_t loads[] = { op_i32_load8_s, op_i32_load8_s, op_i32_load16_u, op_i32_load16_s, op_i32_load,
                                      op_i64_load, op_f32_load, op_f64_load, op_i32_load };
      pop_use();
      access(loads[tos], entry->field_offset(), 0);
      push(type_of(tos));
      return true;
    }
  }
  return false;
}

// Any object has the methods of Object, but one that is not of the interface that
// they are called through must not answer: a verifier lets it get here.
void WasmCompiler::implements_check(Bytecodes::Code c, ResolvedMethodEntry* entry, int receiver) {
  if (c != Bytecodes::_invokeinterface || !entry->is_forced_virtual()) return;
  int klass = temp(I);
  use(peek(receiver));
  access(op_i32_load, oopDesc::klass_offset_in_bytes());
  set(klass);
  subtype(klass, _pool->resolved_klass_at(_pool->uncached_klass_ref_index_at(entry->constant_pool_index())));
  op(op_i32_eqz);
  leave_if();
}

// The receiver of a super call in an interface has to be of that interface.
void WasmCompiler::special_check(Bytecodes::Code c, ResolvedMethodEntry* entry, int receiver) {
  InstanceKlass* caller = _pool->pool_holder();
  if (c != Bytecodes::_invokespecial || !caller->is_interface() || entry->method()->is_object_initializer()) return;
  int klass = temp(I);
  use(peek(receiver));
  access(op_i32_load, oopDesc::klass_offset_in_bytes());
  set(klass);
  subtype(klass, caller);
  op(op_i32_eqz);
  leave_if();
}

void WasmCompiler::invoke() {
  Bytecodes::Code c = code(_bci);
  if (c == Bytecodes::_invokedynamic || raw(_bci) == Bytecodes::_invokehandle) return invoke_adapter();
  int index = cache_index(_bci);
  ResolvedMethodEntry* entry = _cache->resolved_method_entry_at(index);
  int parameters = entry->number_of_parameters();
  int tos = entry->tos_state();
  if (c != Bytecodes::_invokestatic) {
    int above = parameters - 1, receiver = 0;
    while (above > 0) above -= slots(peek(receiver++).type);
    null_check(receiver);
    implements_check(c, entry, receiver);
    special_check(c, entry, receiver);
  }
  Method* callee = nullptr;
  if (c == Bytecodes::_invokestatic || c == Bytecodes::_invokespecial ||
      (is_virtual(c, entry) && entry->is_vfinal())) {
    callee = entry->method();
    if (inline_call(callee, parameters)) return;
    if (callee->is_method_handle_intrinsic()) return invoke_linked(callee, parameters, tos);
  }
  int vtable_index = -1;
  Klass* klass = nullptr;
  Method* likely = callee;
  if (callee == nullptr) {
    klass = seen_class(entry);
    likely = klass == nullptr ? nullptr : seen_target(entry, klass);
    if (is_virtual(c, entry)) {
      vtable_index = entry->table_index();
      if (likely == nullptr) likely = declared_target(vtable_index);
      klass = nullptr;  // the vtable tells
    }
  }
  if (likely != nullptr && c == Bytecodes::_invokeinterface && !likely->is_public() && vtable_index >= 0) likely = nullptr;  // see call_target
  if (_copies && inline_small(likely, parameters, tos, vtable_index, klass)) return;
  write_state(_bci, true);
  call_target(callee, parameters, tos, vtable_index);
  after_call(parameters, tos);
}

// invokedynamic and invokehandle: the method that the interpreter resolved, and
// for most a last argument that goes with it.
void WasmCompiler::invoke_adapter() {
  Method* callee;
  int parameters, appendix = -1;
  if (code(_bci) == Bytecodes::_invokedynamic) {
    ResolvedIndyEntry* entry = _cache->resolved_indy_entry_at(Bytes::get_native_u4(at(_bci + 1)));
    callee = entry->method();
    parameters = entry->num_parameters();
    if (entry->has_appendix()) appendix = entry->resolved_references_index();
  } else {
    ResolvedMethodEntry* entry = _cache->resolved_method_entry_at(cache_index(_bci));
    callee = entry->method();
    parameters = entry->number_of_parameters();
    if (entry->has_appendix()) appendix = entry->resolved_references_index();
    // The interpreter says whose handle is null. The adapter's words would be about its own variable.
    int above = parameters - (appendix >= 0 ? 1 : 0) - 1, receiver = 0;
    while (above > 0) above -= slots(peek(receiver++).type);
    null_check(receiver);
  }
  // The method's result may be wider than what the bytecode names.
  int tos = as_TosState(callee->result_type());
  if (callee->is_method_handle_intrinsic()) return invoke_linked(callee, parameters, tos);
  if (appendix >= 0) {
    load_resolved_reference(appendix);
    push(A);
  }
  if (_copies && raw(_bci) == Bytecodes::_invokehandle) {
    Method* linked = seen_access(_cache->resolved_method_entry_at(cache_index(_bci)));
    if (linked != nullptr && inline_small(callee, parameters, tos, -1, nullptr, linked)) return;
  }
  write_state(_bci, true);
  get(0);
  call_method(callee);
  check_call(parameters, tos);
  after_call(parameters, tos);
}

// MethodHandle.invokeBasic, linkToStatic and so on, which call what their
// first argument, or the last, names.
void WasmCompiler::invoke_linked(Method* callee, int parameters, int tos) {
  vmIntrinsics::ID id = callee->intrinsic_id();
  int target = temp(I);
  int receiver = 0;
  if (id != vmIntrinsics::_linkToStatic) {
    for (int above = parameters - 1; above > 0; ) above -= slots(peek(receiver++).type);
  }
  if (id == vmIntrinsics::_invokeBasic) {
    null_check(receiver);
    use(peek(receiver));
    access(op_i32_load, java_lang_invoke_MethodHandle::form_offset());
    access(op_i32_load, java_lang_invoke_LambdaForm::vmentry_offset());
    access(op_i32_load, java_lang_invoke_MemberName::method_offset());
    access(op_i32_load, java_lang_invoke_ResolvedMethodName::vmtarget_offset());
    set(target);
  } else if (id == vmIntrinsics::_linkToStatic || id == vmIntrinsics::_linkToSpecial) {
    // The forms of handles leave this to the call.
    if (id == vmIntrinsics::_linkToSpecial) null_check(receiver);
    pop_use();
    parameters--;
    access(op_i32_load, java_lang_invoke_MemberName::method_offset());
    access(op_i32_load, java_lang_invoke_ResolvedMethodName::vmtarget_offset());
    set(target);
  } else if (id == vmIntrinsics::_linkToVirtual || id == vmIntrinsics::_linkToInterface) {
    null_check(receiver);
    if (id == vmIntrinsics::_linkToVirtual) {
      STATIC_ASSERT(sizeof(vtableEntry) == wordSize);
      use(peek(receiver));
      access(op_i32_load, oopDesc::klass_offset_in_bytes());
      use(peek(0));
      access(op_i32_load, java_lang_invoke_MemberName::vmindex_offset());
      i32(LogBytesPerWord);
      op(op_i32_shl);
      op(op_i32_add);
      access(op_i32_load, in_bytes(Klass::vtable_start_offset()) + in_bytes(vtableEntry::method_offset()));
      set(target);
    } else {
      use(peek(0));
      use(peek(receiver));
      call(help_find_linked);
      tee(target);
      op(op_i32_eqz);
      leave_if();
    }
    pop();
    parameters--;
  } else {
    // An intrinsic that HotSpot has its own code for.
    i32(callee);
    set(target);
  }
  write_state(_bci, true);
  get(0);
  get(target);
  call_method(nullptr);
  check_call(parameters, tos);
  after_call(parameters, tos);
}

void WasmCompiler::load_resolved_reference(int index) {
  i32(_cache);
  access(op_i32_load, in_bytes(ConstantPoolCache::resolved_references_offset()));
  access(op_i32_load, 0);
  access(op_i32_load, objArrayOopDesc::base_offset_in_bytes() + index * heapOopSize);
}

// The ordinary call, with the frame written. It is an interface's if there is
// neither a method nor an index.
void WasmCompiler::call_target(Method* callee, int parameters, int tos, int vtable_index) {
  Value receiver = { A, Value::memory, true, true, 0, _depth - parameters, 0 };
  if (vtable_index >= 0 && code(_bci) == Bytecodes::_invokeinterface) {
    // A method of Object that this class has made less than public: the interpreter throws.
    load_target(receiver, vtable_index);
    access(op_i32_load16_u, in_bytes(Method::access_flags_offset()), 1);
    i32(JVM_ACC_PUBLIC);
    op(op_i32_and);
    op(op_i32_eqz);
    leave_if();
  }
  if (callee != nullptr) {
    get(0);
    call_method(callee);
  } else if (vtable_index >= 0 && _entry->bci == 0 &&
             _method->has_vtable_index() && _method->vtable_index() == vtable_index) {
    // Likely a recursion.
    int target = temp(I);
    load_target(receiver, vtable_index);
    tee(target);
    i32(_method);
    op(op_i32_eq);
    begin(op_if, wasm_type[I]);
    get(0);
    call_method(_method);
    otherwise();
    get(0);
    get(target);
    call_method(nullptr);
    end();
  } else if (vtable_index >= 0) {
    get(0);
    load_target(receiver, vtable_index);
    call_method(nullptr);
  } else {
    WasmCallCache* cache = (WasmCallCache*) os::malloc(sizeof(WasmCallCache), mtCompiler);
    if (cache != nullptr) {
      memset((void*) cache, 0, sizeof(WasmCallCache));
      cache->next = _entry->caches;
      _entry->caches = cache;
    } else {
      lists_short = true;
    }
    int target = temp(L), found = temp(I), klass = temp(I);
    get(0);
    use(receiver);
    access(op_i32_load, oopDesc::klass_offset_in_bytes());
    tee(klass);
    i32(WasmCallCache::shift - LogBytesPerLong);
    op(op_i32_shr_u);
    i32((WasmCallCache::size - 1) * BytesPerLong);
    op(op_i32_and);
    i32(cache);
    op(op_i32_add);
    atomic(0x11, 0, 3);
    tee(target);
    op(op_i32_wrap);
    get(klass);
    op(op_i32_eq);
    begin(op_if, wasm_type[I]);
    get(target);
    i64(32);
    op(op_i64_shr_u);
    op(op_i32_wrap);
    otherwise();
    get(0);
    i32(cache_index(_bci));
    i32(cache);
    call(help_find_interface);
    tee(found);
    op(op_i32_eqz);
    begin(op_if);
    i32(WasmJit::resume);
    leave_function();
    end();
    get(found);
    end();
    call_method(nullptr);
  }
  check_call(parameters, tos);
}

// ---- small methods ---------------------------------------------------------

// A call becomes
//
//   block end
//     block slow
//       the method's code, with "set the result, br end" where it returns
//     end
//     the ordinary call
//   end
//
// The method's code has no frame and no safepoint. Where it meets something
// that it cannot do, or that throws an exception, it goes to the ordinary
// call, which begins again. By then it must not have changed anything; where
// it would have, the method is not inlined. Its branches only go forward, and
// what follows a branch is there once for each side. An exception that the
// method would catch is one too: the ordinary call throws it again and gets to
// the handler, which is no part of the copy.

void WasmCompiler::slow(int branch_op) {
  if (_stored) _inline_failed = true;
  branch(branch_op, slow_label);
}

bool WasmCompiler::is_small(Method* callee, int most) {
  if (callee == nullptr || callee->is_native() || callee->is_abstract() || callee->is_synchronized() ||
      callee->has_monitors() || callee->code_size() > most) {
    return false;
  }
  InstanceKlass* holder = callee->method_holder();
  if (!holder->is_linked() || callee->constants()->cache() == nullptr) return false;
  if (callee->is_static() && !holder->is_initialized()) return false;
  if (callee->is_object_initializer() && holder->super() == nullptr) return false;  // see inline_call
  return _depth + callee->max_stack() <= _method->max_stack() + inline_stack;
}

// What a virtual call reaches if the receiver's class does not override it.
Method* WasmCompiler::declared_target(int vtable_index) {
  ResolvedMethodEntry* entry = _cache->resolved_method_entry_at(cache_index(_bci));
  int index = _pool->uncached_klass_ref_index_at(entry->constant_pool_index());
  if (!_pool->tag_at(index).is_klass()) return nullptr;
  Klass* klass = _pool->resolved_klass_at(index);
  if (klass->is_interface()) klass = vmClasses::Object_klass();
  if (!klass->is_instance_klass() || vtable_index >= klass->vtable_length()) return nullptr;
  return klass->method_at_vtable(vtable_index);
}

void WasmCompiler::load_target(const Value& receiver, int vtable_index) {
  use(receiver);
  access(op_i32_load, oopDesc::klass_offset_in_bytes());
  access(op_i32_load, in_bytes(Klass::vtable_start_offset()) + vtable_index * vtableEntry::size_in_bytes() +
                      in_bytes(vtableEntry::method_offset()));
}

// The class of the receiver when the interpreter last was here, if code can
// rely on it.
Klass* WasmCompiler::seen_class(ResolvedMethodEntry* entry) {
  Klass* klass = entry->seen_class(WasmJit::unloads());
  if (klass == nullptr || !klass->is_instance_klass() || !lives_as_long(klass, _method)) return nullptr;
  return klass;
}

Method* WasmCompiler::seen_target(ResolvedMethodEntry* entry, Klass* klass) {
  if (is_virtual(code(_bci), entry)) {
    return klass->method_at_vtable(entry->table_index());
  }
  // Private ones are rare here.
  if (entry->is_vfinal()) return nullptr;
  return interface_target(entry, klass);
}

// Gives whether the call is done. What decides if it is this method is the
// receiver's vtable, or its class; without either it always is.
bool WasmCompiler::inline_small(Method* callee, int parameters, int tos, int vtable_index, Klass* klass, Method* linked) {
  if (!is_small(callee, linked == nullptr ? max_inline_size : max_guard_size) || _inline_total > max_inline_total) return false;

  // The ordinary call takes the arguments from the stack, so they stay there.
  int first = _stack.length();
  for (int n = parameters; n > 0; ) {
    Value& v = _stack[--first];
    n -= slots(v.type);
    if (v.kind != Value::memory) continue;
    int local = temp(v.type);
    use(v);
    set(local);
    v.kind = Value::local;
    v.index = local;
  }
  Value arguments[256];
  int count = _stack.length() - first, depth = _depth;
  for (int i = 0; i < count; i++) arguments[i] = _stack[first + i];
  int code_length = _code.length(), labels = _labels.length();
  int result = tos == vtos ? 0 : temp(type_of(tos));
  _inline_failed = _stored = false;
  _inline_work = 0;
  _most_depth = max_inline_depth;
  _most_work = max_inline_work;
  for (int i = 0; i < type_count; i++) _inline_used[i] = 0;

  begin(op_block, 0x40, slow_label + 1);
  begin(op_block, 0x40, slow_label);
  bool done = linked == nullptr ? inline_method(callee, parameters, vtable_index, klass) : inline_access(callee, parameters, linked);
  _inline_total += _inline_work;
  if (done) {
    if (tos != vtos) {
      pop_use();
      set(result);
    }
    branch(op_br, slow_label + 1);
    end();
  } else {
    _code.truncate(code_length);
    _labels.truncate(labels);
  }
  // Back to before the call.
  _stack.truncate(first);
  for (int i = 0; i < count; i++) _stack.add(arguments[i]);
  _depth = depth;
  if (!done) return false;

  write_state(_bci, false);
  call_target(vtable_index < 0 && klass == nullptr ? callee : nullptr, parameters, tos, vtable_index);
  while (parameters > 0) parameters -= slots(pop().type);
  if (tos != vtos) {
    push_memory(type_of(tos));
    pop_use();
    set(result);
  }
  reload();
  end();
  if (tos != vtos) {
    get(result);
    push(type_of(tos));
  }
  return true;
}

// The method's code, with the arguments on the stack. They make way for the
// result. False: the ordinary call has to do it.
bool WasmCompiler::inline_method(Method* callee, int parameters, int vtable_index, Klass* klass) {
  int first = _stack.length();
  for (int n = parameters; n > 0; ) n -= slots(_stack[--first].type);
  if (vtable_index >= 0) {
    load_target(_stack[first], vtable_index);
    i32(callee);
    op(op_i32_ne);
    slow(op_br_if);
  } else if (klass != nullptr) {
    use(_stack[first]);
    access(op_i32_load, oopDesc::klass_offset_in_bytes());
    i32(klass);
    op(op_i32_ne);
    slow(op_br_if);
  }

  // This now is the method.
  ConstantPool* pool = _pool;
  ConstantPoolCache* cache = _cache;
  address base = _base;
  byte_t* caller_raw = _raw;
  List<Value>* caller_locals = _inline_locals;
  int bci = _bci, next = _next, returns = _returns, caller_result = _result, depth = _depth;
  bool return_stored = _return_stored;
  BasicType caller_type = _result_type;
  const bool caller_constructor = _inline_constructor;

  List<byte_t> raw;
  List<Value> locals;
  Value none = {};
  locals.fill(callee->max_locals() + 1, none);
  int slot = 0;
  for (int i = first; i < _stack.length(); i++) {
    Value v = _stack[i];
    v.in_memory = false;
    if (slot == 0 && !callee->is_static()) v.non_null = true;
    locals[slot] = v;
    slot += slots(v.type);
  }
  for (int i = 0; i < callee->code_size(); i++) raw.add(callee->code_base()[i]);
  if (lists_short) return false;  // the bytecodes are read as they lie there
  _pool = callee->constants();
  _cache = _pool->cache();
  _base = callee->code_base();
  _raw = raw.data();
  _inline_locals = &locals;
  _result_type = callee->result_type();
  _inline_constructor = callee->is_object_initializer();
  int type = type_of(as_TosState(_result_type));
  _result = _result_type == T_VOID ? 0 : inline_local(type);
  _returns = 0;
  _return_stored = false;
  _inline_depth++;
  begin(op_block, 0x40, slow_label + 1 + _inline_depth);
  inline_path(0, _stack.length());
  end();
  _inline_depth--;
  bool done = !_inline_failed && _returns > 0;
  _stack.truncate(first);
  _depth = depth - parameters;
  if (done && _result_type != T_VOID) push_local(type, _result, false);

  _stored = _return_stored;
  _pool = pool;
  _cache = cache;
  _base = base;
  _raw = caller_raw;
  _inline_locals = caller_locals;
  _bci = bci;
  _next = next;
  _returns = returns;
  _result = caller_result;
  _return_stored = return_stored;
  _result_type = caller_type;
  _inline_constructor = caller_constructor;
  return done;
}

void WasmCompiler::inline_return() {
  // As in return_value: another thread that gets the object must see its final fields.
  if (_inline_constructor && wasm_orders_weakly) fence();
  if (_result_type != T_VOID) {
    pop_use();
    switch (_result_type) {
      case T_BOOLEAN: i32(1); op(op_i32_and); break;
      case T_BYTE:    op(op_i32_extend8); break;
      case T_SHORT:   op(op_i32_extend16); break;
      case T_CHAR:    i32(0xffff); op(op_i32_and); break;
      default: break;
    }
    set(_result);
  }
  _returns++;
  _return_stored |= _stored;
  branch(op_br, slow_label + 1 + _inline_depth);
}

// From this bytecode to all ends. The method's expression stack begins at
// `bottom` in _stack.
void WasmCompiler::inline_path(int bci, int bottom) {
  while (!_inline_failed) {
    if (++_inline_work > _most_work) {
      _inline_failed = true;
      return;
    }
    _bci = bci;
    _next = bci + length_at(bci);
    Bytecodes::Code c = code(bci);
    if (must_exit(bci)) return slow(op_br);
    if (is_return(c)) return raw(bci) == Bytecodes::_return_register_finalizer ? slow(op_br) : inline_return();
    if (is_goto(c) || is_if(c)) {
      int target = bci + (c == Bytecodes::_goto_w ? s4(bci + 1) : s2(bci + 1));
      if (target <= bci) return slow(op_br);
      if (is_goto(c)) {
        bci = target;
        continue;
      }
      condition();
      List<Value> stack, locals;
      for (int i = bottom; i < _stack.length(); i++) stack.add(_stack[i]);
      locals.add_all(*_inline_locals);
      int depth = _depth;
      bool stored = _stored;
      begin(op_if);
      inline_path(target, bottom);
      end();
      _stack.truncate(bottom);
      _stack.add_all(stack);
      _inline_locals->clear();
      _inline_locals->add_all(locals);
      _depth = depth;
      _stored = stored;
      bci = bci + length_at(bci);
      continue;
    }
    switch (c) {
      case Bytecodes::_invokevirtual: case Bytecodes::_invokespecial: case Bytecodes::_invokestatic:
      case Bytecodes::_invokeinterface:
        if (!inline_invoke()) return;
        break;
      case Bytecodes::_invokedynamic:
      case Bytecodes::_new: case Bytecodes::_newarray: case Bytecodes::_anewarray: case Bytecodes::_multianewarray:
      case Bytecodes::_monitorenter: case Bytecodes::_monitorexit:
      case Bytecodes::_tableswitch: case Bytecodes::_lookupswitch: case Bytecodes::_wide:
        return slow(op_br);
      case Bytecodes::_putfield: case Bytecodes::_putstatic:
      case Bytecodes::_iastore: case Bytecodes::_lastore: case Bytecodes::_fastore: case Bytecodes::_dastore:
      case Bytecodes::_aastore: case Bytecodes::_bastore: case Bytecodes::_castore: case Bytecodes::_sastore:
        instruction();
        _stored = true;
        break;
      default:
        instruction();
    }
    bci = _next;
  }
}

// A call in a method that is being inlined. False: the path ends here.
bool WasmCompiler::inline_invoke() {
  Bytecodes::Code c = code(_bci);
  ResolvedMethodEntry* entry = _cache->resolved_method_entry_at(cache_index(_bci));
  int parameters = entry->number_of_parameters();
  if (raw(_bci) == Bytecodes::_invokehandle) {
    Method* linked = _linked == nullptr ? seen_access(entry) : nullptr;
    if (linked == nullptr || _inline_depth == _most_depth || !is_small(entry->method(), max_guard_size)) {
      slow(op_br);
      return false;
    }
    int above = parameters - 2, receiver = 0;
    while (above > 0) above -= slots(peek(receiver++).type);
    null_check(receiver);
    load_resolved_reference(entry->resolved_references_index());
    push(A, true);
    return inline_access(entry->method(), parameters, linked);
  }
  if (c != Bytecodes::_invokestatic) {
    int above = parameters - 1, receiver = 0;
    while (above > 0) above -= slots(peek(receiver++).type);
    null_check(receiver);
    implements_check(c, entry, receiver);
    special_check(c, entry, receiver);
  }
  Method* callee;
  int vtable_index = -1;
  Klass* klass = nullptr;
  if (is_virtual(c, entry) ? entry->is_vfinal() : c != Bytecodes::_invokeinterface) {
    callee = entry->method();
    if (inline_call(callee, parameters)) return true;
    if (_linked != nullptr && _bci == _linked_bci && callee->intrinsic_id() == vmIntrinsics::_linkToStatic && is_small(_linked)) {
      pop_use();
      access(op_i32_load, java_lang_invoke_MemberName::method_offset());
      access(op_i32_load, java_lang_invoke_ResolvedMethodName::vmtarget_offset());
      i32(_linked);
      op(op_i32_ne);
      slow(op_br_if);
      Method* linked = _linked;
      _linked = nullptr;
      bool done = inline_method(linked, parameters - 1, -1, nullptr);
      if (done && callee->result_type() == T_VOID && linked->result_type() != T_VOID) pop();
      _linked = linked;
      return done;
    }
  } else {
    klass = seen_class(entry);
    callee = klass == nullptr ? nullptr : seen_target(entry, klass);
    if (is_virtual(c, entry)) {
      vtable_index = entry->table_index();
      if (callee == nullptr) callee = declared_target(vtable_index);
      klass = nullptr;
    }
  }
  if (_inline_depth == _most_depth || !is_small(callee) ||
      (vtable_index >= 0 && c == Bytecodes::_invokeinterface && !callee->is_public())) {  // see call_target
    slow(op_br);
    return false;
  }
  return inline_method(callee, parameters, vtable_index, klass);
}

// ---- the accesses of a VarHandle ----
//
// handle.set(...) calls a guard, a static method that finds in the handle's form what does the
// access for it, and calls that by linkToStatic. The interpreter notes which one it was
// (see_access). The guard is copied, and that method into it, which the code compares with
// what the handle at hand has. So a loop of accesses has no call left.

static int field_offset(oop object, const char* name, const char* signature) {
  InstanceKlass* holder = InstanceKlass::cast(object->klass());
  // They are there, if the class has the field.
  TempNewSymbol n = SymbolTable::probe(name, (int) strlen(name)), s = SymbolTable::probe(signature, (int) strlen(signature));
  fieldDescriptor found;
  if (n == nullptr || s == nullptr) return -1;
  // -1: this library is another one, and nothing is noted.
  return holder->find_field(n, s, &found) == nullptr ? -1 : found.offset();
}

void WasmJit::see_access(ResolvedMethodEntry* entry, oop handle, oop descriptor) {
  static InstanceKlass* volatile guards = nullptr;
  InstanceKlass* holder = entry->method()->method_holder();
  if (holder != guards) {
    if (guards != nullptr || !holder->class_loader_data()->is_the_null_class_loader_data() ||
        !holder->name()->equals("java/lang/invoke/VarHandleGuards")) return;
    guards = holder;
  }
  static volatile int form_offset = 0, methods_offset = 0, mode_offset = 0;
  const int seen = unloads();
  if (form_offset == 0) form_offset = field_offset(handle, "vform", "Ljava/lang/invoke/VarForm;");
  if (mode_offset == 0) mode_offset = field_offset(descriptor, "mode", "I");
  if (form_offset < 0 || mode_offset < 0) return;
  oop form = handle->obj_field(form_offset);
  if (form == nullptr) return;
  if (methods_offset == 0) methods_offset = field_offset(form, "memberName_table", "[Ljava/lang/invoke/MemberName;");
  if (methods_offset < 0) return;
  objArrayOop methods = (objArrayOop) form->obj_field(methods_offset);
  const int mode = descriptor->int_field(mode_offset);
  if (methods == nullptr || mode < 0 || mode >= methods->length()) return;
  oop member = methods->obj_at(mode);
  Method* target = member == nullptr ? nullptr : java_lang_invoke_MemberName::vmtarget(member);
  if (target != nullptr) entry->see_class((Klass*) (void*) target, seen);
}

// Whether the method takes what the guard was called with, all but the last, and gives what the
// guard gives, or something where the guard gives nothing: a result that nobody takes. Where the
// call converts, as an int for the handle of a long, the guard does not call the method but goes by asType. A copy would have an i32 where an i64 belongs, and the
// engine refuses the whole module, though that part of it is never run.
bool WasmCompiler::is_direct_access(Method* guard, Method* target) {
  SignatureStream given(guard->signature()), taken(target->signature());
  for (; !taken.at_return_type(); given.next(), taken.next()) {
    if (given.at_return_type() || type_of(as_TosState(given.type())) != type_of(as_TosState(taken.type()))) return false;
  }
  if (given.at_return_type()) return false;
  given.next();
  if (!given.at_return_type()) return false;
  if (given.type() == T_VOID || taken.type() == T_VOID) return given.type() == T_VOID;
  return type_of(as_TosState(given.type())) == type_of(as_TosState(taken.type()));
}

Method* WasmCompiler::seen_access(ResolvedMethodEntry* entry) {
  Method* target = (Method*) (void*) entry->seen_class(WasmJit::unloads());
  if (target == nullptr || !entry->has_appendix() || !target->is_static() || !lives_as_long(target->method_holder(), _method) ||
      !is_direct_access(entry->method(), target)) return nullptr;
  return target;
}

bool WasmCompiler::inline_access(Method* guard, int parameters, Method* linked) {
  _linked_bci = -1;
  // A guard that gives nothing has two such calls, the second for a method that gives something:
  // one is copied, the one this method goes by.
  bool dropped = guard->result_type() == T_VOID && linked->result_type() != T_VOID;
  for (int bci = 0; (_linked_bci < 0 || dropped) && bci < guard->code_size(); ) {
    address p = guard->code_base() + bci;
    Bytecodes::Code c = Bytecodes::java_code((Bytecodes::Code) *p);
    if (c == Bytecodes::_invokestatic) {
      Method* callee = guard->constants()->cache()->resolved_method_entry_at(Bytes::get_native_u2(p + 1))->method();
      if (callee != nullptr && callee->intrinsic_id() == vmIntrinsics::_linkToStatic) _linked_bci = bci;
    }
    bci += Bytecodes::length_for_code_at(c, p);
  }
  if (_linked_bci < 0) {
    slow(op_br);
    return false;
  }
  _most_depth = max_access_depth;
  _most_work = max_access_work;
  _linked = linked;
  bool done = inline_method(guard, parameters, -1, nullptr);
  _linked = nullptr;
  return done;
}

// ---- objects ----

void WasmCompiler::allocate() {
  int index = u2_at(_bci + 1);
  InstanceKlass* klass = InstanceKlass::cast(_pool->resolved_klass_at(index));
  int result = temp(A);
  bool fast = UseTLAB && klass->can_be_fastpath_allocated();
  if (fast) {
    int size = (int) (klass->size_helper() * HeapWordSize);
    int top = temp(I);
    get(_thread);
    access(op_i32_load, in_bytes(JavaThread::tlab_top_offset()));
    tee(result);
    i32(size);
    op(op_i32_add);
    tee(top);
    get(_thread);
    access(op_i32_load, in_bytes(JavaThread::tlab_end_offset()));
    op(op_i32_gt_u);
    begin(op_if);
  }
  write_state(_bci, false);
  get(0);
  i32(index);
  call(help_new);
  tee(result);
  op(op_i32_eqz);
  check_allocated();
  if (fast) {
    int size = (int) (klass->size_helper() * HeapWordSize);
    int header = oopDesc::header_size() * HeapWordSize;
    reload();
    otherwise();
    get(_thread);
    get(result);
    i32(size);
    op(op_i32_add);
    access(op_i32_store, in_bytes(JavaThread::tlab_top_offset()));
    if (!ZeroTLAB) {
      if (size - header > 128) {
        get(result);
        i32(header);
        op(op_i32_add);
        i32(0);
        i32(size - header);
        op(op_prefix);
        op(0x0b);
        op(0);
      } else {
        int at = header;
        for (; at + 8 <= size; at += 8) {
          get(result);
          i64(0);
          access(op_i64_store, at);
        }
        if (at < size) {
          get(result);
          i32(0);
          access(op_i32_store, at);
        }
      }
    }
    get(result);
    i32((int) markWord::prototype().value());
    access(op_i32_store, oopDesc::mark_offset_in_bytes());
    get(result);
    i32(klass);
    access(op_i32_store, oopDesc::klass_offset_in_bytes());
    end();
  } else {
    reload();
  }
  // Who gets the object from another thread must see its class.
  if (wasm_orders_weakly) fence();
  get(result);
  push(A, true);
}

void WasmCompiler::allocate_array() {
  bool objects = code(_bci) == Bytecodes::_anewarray;
  BasicType element = objects ? T_OBJECT : (BasicType) *at(_bci + 1);
  Klass* klass = objects ? _pool->resolved_klass_at(u2_at(_bci + 1))->array_klass_or_null()
                         : Universe::typeArrayKlass(element);
  int result = temp(A);
  int length = in_local(peek(0));
  bool fast = UseTLAB && klass != nullptr;
  if (fast) {
    // Short ones here, as the allocator would.
    const int max_bytes = 512;
    int shift = exact_log2(type2aelembytes(element));
    int base = arrayOopDesc::base_offset_in_bytes(element), at = oopDesc::header_size() * HeapWordSize;
    int top = temp(I), p = temp(I);
    begin(op_block);
    begin(op_block);
    get(length);
    i32(max_bytes >> shift);
    op(op_i32_gt_u);
    op_index(op_br_if, 0);
    get(_thread);
    access(op_i32_load, in_bytes(JavaThread::tlab_top_offset()));
    tee(result);
    get(length);
    i32(shift);
    op(op_i32_shl);
    i32(base + MinObjAlignmentInBytesMask);
    op(op_i32_add);
    i32(~MinObjAlignmentInBytesMask);
    op(op_i32_and);
    op(op_i32_add);
    tee(top);
    get(_thread);
    access(op_i32_load, in_bytes(JavaThread::tlab_end_offset()));
    op(op_i32_gt_u);
    op_index(op_br_if, 0);
    get(_thread);
    get(top);
    access(op_i32_store, in_bytes(JavaThread::tlab_top_offset()));
    get(result);
    set(p);
    begin(op_loop);
    get(p);
    i64(0);
    access(op_i64_store, at);
    get(p);
    i32(8);
    op(op_i32_add);
    tee(p);
    i32(at);
    op(op_i32_add);
    get(top);
    op(op_i32_lt_u);
    op_index(op_br_if, 0);
    end();
    get(result);
    i32((int) markWord::prototype().value());
    access(op_i32_store, oopDesc::mark_offset_in_bytes());
    get(result);
    i32(klass);
    access(op_i32_store, oopDesc::klass_offset_in_bytes());
    get(result);
    get(length);
    access(op_i32_store, arrayOopDesc::length_offset_in_bytes());
    op_index(op_br, 1);
    end();
  }
  write_state(_bci, false);
  get(0);
  i32(objects ? u2_at(_bci + 1) : *this->at(_bci + 1));
  get(length);
  call(objects ? help_anewarray : help_newarray);
  tee(result);
  op(op_i32_eqz);
  check_allocated();
  reload();
  if (fast) end();
  if (wasm_orders_weakly) fence();
  pop();
  get(result);
  push(A, true);
}

// Whether the class is a subtype, on the wasm stack.
void WasmCompiler::subtype(int klass, Klass* of) {
  get(klass);
  i32(of);
  op(op_i32_eq);
  if (of->is_instance_klass() && InstanceKlass::cast(of)->is_final()) return;
  begin(op_if, wasm_type[I]);
  i32(1);
  otherwise();
  if (of->can_be_primary_super()) {
    get(klass);
    access(op_i32_load, of->super_check_offset());
    i32(of);
    op(op_i32_eq);
  } else {
    get(klass);
    access(op_i32_load, in_bytes(Klass::secondary_super_cache_offset()));
    i32(of);
    op(op_i32_eq);
    begin(op_if, wasm_type[I]);
    i32(1);
    otherwise();
    get(klass);
    i32(of);
    call(help_is_subtype);
    end();
  }
  end();
}

void WasmCompiler::check_cast(bool is_test) {
  if (!_pool->tag_at(u2_at(_bci + 1)).is_klass()) {
    // Only null has been here, for which nobody has to know the class.
    use(peek(0));
    if (_inline_depth > 0) {
      slow(op_br_if);
    } else {
      begin(op_if);
      leave(_bci, true);
      end();
    }
    if (is_test) {
      pop();
      push_constant(I, 0);
    }
    return;
  }
  Klass* of = _pool->resolved_klass_at(u2_at(_bci + 1));
  int object = in_local(peek(0));
  int klass = temp(I);
  if (is_test) {
    pop();
    get(object);
    begin(op_if, wasm_type[I]);
    get(object);
    access(op_i32_load, oopDesc::klass_offset_in_bytes());
    set(klass);
    subtype(klass, of);
    otherwise();
    i32(0);
    end();
    push(I);
    return;
  }
  get(object);
  begin(op_if);
  get(object);
  access(op_i32_load, oopDesc::klass_offset_in_bytes());
  set(klass);
  subtype(klass, of);
  op(op_i32_eqz);
  leave_if();
  end();
}

void WasmCompiler::monitor(bool enter) {
  null_check(0);
  if (enter) {
    write_state(_bci, true);
    get(0);
    i32(0);
    call(help_monitorenter);
    int result = temp(I);
    tee(result);
    begin(op_if);
    get(result);
    i32(1);
    op(op_i32_and);  // WasmJit::exception or resume
    leave_function();
    end();
    load_stack_base();
    pop();
    after_safepoint();
  } else {
    get(0);
    use(peek(0));
    call(help_monitorexit);
    op(op_i32_eqz);
    leave_if();
    pop();
  }
}

void WasmCompiler::return_value() {
  _ended = true;
  if (_entry->bci != 0) {
    // The frame is the interpreter's own.
    leave(_bci);
    return;
  }
  if (raw(_bci) == Bytecodes::_return_register_finalizer) {
    load_local(0, A);
    pop_use();
    access(op_i32_load, oopDesc::klass_offset_in_bytes());
    access(op_i32_load8_u, in_bytes(Klass::misc_flags_offset()), 0);
    i32(KlassFlags::_misc_has_finalizer);
    op(op_i32_and);
    leave_if();
  }
  emit_poll(_bci);
  if (_method->has_monitors()) {
    get(0);
    i32(0);
    call(help_unlock_method);
    op(op_i32_eqz);
    leave_if();
  }
  if (_method->is_object_initializer() && wasm_orders_weakly) fence();
  // The frame goes first: the result may lie on its last words.
  get(_thread);
  get(0);
  access(op_i32_load, next_frame_offset);
  access(op_i32_store, in_bytes(JavaThread::top_zero_frame_offset()));
  if (code(_bci) != Bytecodes::_return) {
    // Where the first argument was.
    Value v = pop();
    get(0);
    use(v);
    switch (_method->result_type()) {
      case T_BOOLEAN: i32(1); op(op_i32_and); break;
      case T_BYTE:    op(op_i32_extend8); break;
      case T_SHORT:   op(op_i32_extend16); break;
      case T_CHAR:    i32(0xffff); op(op_i32_and); break;
      default: break;
    }
    access(store_op[v.type], locals_offset(0) + (1 - slots(v.type)) * wordSize);
  }
  i32(WasmJit::returned);
  leave_function();
}

// ---- the rest ----

void WasmCompiler::stack_op() {
  Bytecodes::Code c = code(_bci);
  // By values. A long or double is one that takes two slots.
  Value a = pop();
  bool wide = slots(a.type) == 2;
  switch (c) {
    case Bytecodes::_pop:
      return;
    case Bytecodes::_pop2:
      if (!wide) pop();
      return;
    default:
      break;
  }
  #define PUSH(x) { Value v = x; if (v.kind == Value::memory) { v.index = m_##x; v.kind = Value::local; } v.in_memory = false; push_value(v); }
  #define KEEP(x) int m_##x = 0; if (x.kind == Value::memory) { m_##x = new_local(x.type); use(x); set(m_##x); }
  KEEP(a);
  switch (c) {
    case Bytecodes::_dup:
      PUSH(a); PUSH(a);
      break;
    case Bytecodes::_dup_x1: {
      Value b = pop(); KEEP(b);
      PUSH(a); PUSH(b); PUSH(a);
      break;
    }
    case Bytecodes::_dup_x2: {
      Value b = pop(); KEEP(b);
      if (slots(b.type) == 2) {
        PUSH(a); PUSH(b); PUSH(a);
      } else {
        Value d = pop(); KEEP(d);
        PUSH(a); PUSH(d); PUSH(b); PUSH(a);
      }
      break;
    }
    case Bytecodes::_dup2:
      if (wide) {
        PUSH(a); PUSH(a);
      } else {
        Value b = pop(); KEEP(b);
        PUSH(b); PUSH(a); PUSH(b); PUSH(a);
      }
      break;
    case Bytecodes::_dup2_x1: {
      Value b = pop(); KEEP(b);
      if (wide) {
        PUSH(a); PUSH(b); PUSH(a);
      } else {
        Value d = pop(); KEEP(d);
        PUSH(b); PUSH(a); PUSH(d); PUSH(b); PUSH(a);
      }
      break;
    }
    case Bytecodes::_dup2_x2: {
      Value b = pop(); KEEP(b);
      if (wide) {
        if (slots(b.type) == 2) {
          PUSH(a); PUSH(b); PUSH(a);
        } else {
          Value d = pop(); KEEP(d);
          PUSH(a); PUSH(d); PUSH(b); PUSH(a);
        }
      } else {
        Value d = pop(); KEEP(d);
        if (slots(d.type) == 2) {
          PUSH(b); PUSH(a); PUSH(d); PUSH(b); PUSH(a);
        } else {
          Value e = pop(); KEEP(e);
          PUSH(b); PUSH(a); PUSH(e); PUSH(d); PUSH(b); PUSH(a);
        }
      }
      break;
    }
    case Bytecodes::_swap: {
      Value b = pop(); KEEP(b);
      PUSH(a); PUSH(b);
      break;
    }
    default:
      fail("stack");
  }
  #undef PUSH
  #undef KEEP
}

void WasmCompiler::constant_at(int bci) {
  Bytecodes::Code c = code(bci);
  Bytecodes::Code r = raw(bci);
  if (r == Bytecodes::_fast_aldc || r == Bytecodes::_fast_aldc_w) {
    int index = r == Bytecodes::_fast_aldc ? *at(bci + 1) : Bytes::get_native_u2(at(bci + 1));
    if (_pool->resolved_reference_at(index) == Universe::the_null_sentinel()) {
      push_constant(A, 0);
      return;
    }
    load_resolved_reference(index);
    push(A, true);
    return;
  }
  int index = c == Bytecodes::_ldc ? *at(bci + 1) : u2_at(bci + 1);
  constantTag tag = _pool->tag_at(index);
  if (tag.is_int()) {
    push_constant(I, _pool->int_at(index));
  } else if (tag.is_float()) {
    jfloat f = _pool->float_at(index);
    int bits;
    memcpy(&bits, &f, 4);
    push_constant(F, bits);
  } else if (tag.is_long()) {
    push_constant(L, _pool->long_at(index));
  } else if (tag.is_double()) {
    jdouble d = _pool->double_at(index);
    int64_t bits;
    memcpy(&bits, &d, 8);
    push_constant(D, bits);
  } else {
    i32(_pool->resolved_klass_at(index));
    access(op_i32_load, in_bytes(Klass::java_mirror_offset()));
    access(op_i32_load, 0);
    push(A, true);
  }
}

void WasmCompiler::instruction() {
  Bytecodes::Code c = code(_bci);
  // Loads and stores of locals come in fives of four.
  static const byte_t types[] = { I, L, F, D, A };
  if (c >= Bytecodes::_iload && c <= Bytecodes::_aload) return load_local(*at(_bci + 1), types[c - Bytecodes::_iload]);
  if (c >= Bytecodes::_istore && c <= Bytecodes::_astore) return store_local(*at(_bci + 1), types[c - Bytecodes::_istore]);
  if (c >= Bytecodes::_iload_0 && c <= Bytecodes::_aload_3) {
    int n = c - Bytecodes::_iload_0;
    return load_local(n & 3, types[n >> 2]);
  }
  if (c >= Bytecodes::_istore_0 && c <= Bytecodes::_astore_3) {
    int n = c - Bytecodes::_istore_0;
    return store_local(n & 3, types[n >> 2]);
  }
  if (is_return(c)) return return_value();
  #define BASE(t) arrayOopDesc::base_offset_in_bytes(t)
  switch (c) {
    case Bytecodes::_nop: break;
    case Bytecodes::_aconst_null: push_constant(A, 0); break;
    case Bytecodes::_iconst_m1: case Bytecodes::_iconst_0: case Bytecodes::_iconst_1: case Bytecodes::_iconst_2:
    case Bytecodes::_iconst_3: case Bytecodes::_iconst_4: case Bytecodes::_iconst_5:
      push_constant(I, c - Bytecodes::_iconst_0); break;
    case Bytecodes::_lconst_0: case Bytecodes::_lconst_1: push_constant(L, c - Bytecodes::_lconst_0); break;
    case Bytecodes::_fconst_0: push_constant(F, 0); break;
    case Bytecodes::_fconst_1: push_constant(F, 0x3f800000); break;
    case Bytecodes::_fconst_2: push_constant(F, 0x40000000); break;
    case Bytecodes::_dconst_0: push_constant(D, 0); break;
    case Bytecodes::_dconst_1: push_constant(D, 0x3ff0000000000000LL); break;
    case Bytecodes::_bipush: push_constant(I, (int8_t) *at(_bci + 1)); break;
    case Bytecodes::_sipush: push_constant(I, s2(_bci + 1)); break;
    case Bytecodes::_ldc: case Bytecodes::_ldc_w: case Bytecodes::_ldc2_w: constant_at(_bci); break;

    case Bytecodes::_wide: {
      int slot = u2_at(_bci + 2);
      Bytecodes::Code w = (Bytecodes::Code) *at(_bci + 1);
      if (w == Bytecodes::_iinc) increment(slot, s2(_bci + 4));
      else if (w >= Bytecodes::_iload && w <= Bytecodes::_aload) load_local(slot, types[w - Bytecodes::_iload]);
      else if (w >= Bytecodes::_istore && w <= Bytecodes::_astore) store_local(slot, types[w - Bytecodes::_istore]);
      else fail("wide");
      break;
    }
    case Bytecodes::_iinc: increment(*at(_bci + 1), (int8_t) *at(_bci + 2)); break;

    case Bytecodes::_iaload: array_load(I, op_i32_load, 2, BASE(T_INT)); break;
    case Bytecodes::_laload: array_load(L, op_i64_load, 3, BASE(T_LONG)); break;
    case Bytecodes::_faload: array_load(F, op_f32_load, 2, BASE(T_FLOAT)); break;
    case Bytecodes::_daload: array_load(D, op_f64_load, 3, BASE(T_DOUBLE)); break;
    case Bytecodes::_aaload: array_load(A, op_i32_load, 2, BASE(T_OBJECT)); break;
    case Bytecodes::_baload: array_load(I, op_i32_load8_s, 0, BASE(T_BYTE)); break;
    case Bytecodes::_caload: array_load(I, op_i32_load16_u, 1, BASE(T_CHAR)); break;
    case Bytecodes::_saload: array_load(I, op_i32_load16_s, 1, BASE(T_SHORT)); break;
    case Bytecodes::_iastore: array_store(I, op_i32_store, 2, BASE(T_INT)); break;
    case Bytecodes::_lastore: array_store(L, op_i64_store, 3, BASE(T_LONG)); break;
    case Bytecodes::_fastore: array_store(F, op_f32_store, 2, BASE(T_FLOAT)); break;
    case Bytecodes::_dastore: array_store(D, op_f64_store, 3, BASE(T_DOUBLE)); break;
    case Bytecodes::_aastore: object_store(); break;
    case Bytecodes::_bastore: array_store(I, op_i32_store8, 0, BASE(T_BYTE)); break;
    case Bytecodes::_castore: array_store(I, op_i32_store16, 1, BASE(T_CHAR)); break;
    case Bytecodes::_sastore: array_store(I, op_i32_store16, 1, BASE(T_SHORT)); break;

    case Bytecodes::_pop: case Bytecodes::_pop2: case Bytecodes::_dup: case Bytecodes::_dup_x1:
    case Bytecodes::_dup_x2: case Bytecodes::_dup2: case Bytecodes::_dup2_x1: case Bytecodes::_dup2_x2:
    case Bytecodes::_swap: stack_op(); break;

    case Bytecodes::_iadd: binary(I, op_i32_add); break;
    case Bytecodes::_ladd: binary(L, op_i64_add); break;
    case Bytecodes::_fadd: binary(F, op_f32_add); break;
    case Bytecodes::_dadd: binary(D, op_f64_add); break;
    case Bytecodes::_isub: binary(I, op_i32_sub); break;
    case Bytecodes::_lsub: binary(L, op_i64_sub); break;
    case Bytecodes::_fsub: binary(F, op_f32_sub); break;
    case Bytecodes::_dsub: binary(D, op_f64_sub); break;
    case Bytecodes::_imul: binary(I, op_i32_mul); break;
    case Bytecodes::_lmul: binary(L, op_i64_mul); break;
    case Bytecodes::_fmul: binary(F, op_f32_mul); break;
    case Bytecodes::_dmul: binary(D, op_f64_mul); break;
    case Bytecodes::_idiv: divide(I, false); break;
    case Bytecodes::_ldiv: divide(L, false); break;
    case Bytecodes::_fdiv: binary(F, op_f32_div); break;
    case Bytecodes::_ddiv: binary(D, op_f64_div); break;
    case Bytecodes::_irem: divide(I, true); break;
    case Bytecodes::_lrem: divide(L, true); break;
    case Bytecodes::_frem: case Bytecodes::_drem: {
      bool is_float = c == Bytecodes::_frem;
      Value right = pop(), left = pop();
      use(left);
      use(right);
      call(is_float ? help_frem : help_drem);
      push(is_float ? F : D);
      break;
    }
    case Bytecodes::_ineg: {
      Value v = pop();
      i32(0);
      use(v);
      op(op_i32_sub);
      push(I);
      break;
    }
    case Bytecodes::_lneg: {
      Value v = pop();
      i64(0);
      use(v);
      op(op_i64_sub);
      push(L);
      break;
    }
    case Bytecodes::_fneg: unary(F, op_f32_neg, F); break;
    case Bytecodes::_dneg: unary(D, op_f64_neg, D); break;
    case Bytecodes::_ishl: shift(I, op_i32_shl); break;
    case Bytecodes::_lshl: shift(L, op_i64_shl); break;
    case Bytecodes::_ishr: shift(I, op_i32_shr_s); break;
    case Bytecodes::_lshr: shift(L, op_i64_shr_s); break;
    case Bytecodes::_iushr: shift(I, op_i32_shr_u); break;
    case Bytecodes::_lushr: shift(L, op_i64_shr_u); break;
    case Bytecodes::_iand: binary(I, op_i32_and); break;
    case Bytecodes::_land: binary(L, op_i64_and); break;
    case Bytecodes::_ior: binary(I, op_i32_or); break;
    case Bytecodes::_lor: binary(L, op_i64_or); break;
    case Bytecodes::_ixor: binary(I, op_i32_xor); break;
    case Bytecodes::_lxor: binary(L, op_i64_xor); break;

    case Bytecodes::_i2l: unary(I, op_i64_extend_s, L); break;
    case Bytecodes::_i2f: unary(I, op_f32_from_i32, F); break;
    case Bytecodes::_i2d: unary(I, op_f64_from_i32, D); break;
    case Bytecodes::_l2i: unary(L, op_i32_wrap, I); break;
    case Bytecodes::_l2f: unary(L, op_f32_from_i64, F); break;
    case Bytecodes::_l2d: unary(L, op_f64_from_i64, D); break;
    case Bytecodes::_f2i: truncate(0, F, I); break;
    case Bytecodes::_f2l: truncate(4, F, L); break;
    case Bytecodes::_f2d: unary(F, op_f64_promote, D); break;
    case Bytecodes::_d2i: truncate(2, D, I); break;
    case Bytecodes::_d2l: truncate(6, D, L); break;
    case Bytecodes::_d2f: unary(D, op_f32_demote, F); break;
    case Bytecodes::_i2b: unary(I, op_i32_extend8, I); break;
    case Bytecodes::_i2s: unary(I, op_i32_extend16, I); break;
    case Bytecodes::_i2c: pop_use(); i32(0xffff); op(op_i32_and); push(I); break;

    case Bytecodes::_lcmp: compare(L, false); break;
    case Bytecodes::_fcmpl: compare(F, false); break;
    case Bytecodes::_fcmpg: compare(F, true); break;
    case Bytecodes::_dcmpl: compare(D, false); break;
    case Bytecodes::_dcmpg: compare(D, true); break;

    case Bytecodes::_getstatic: field(true, false); break;
    case Bytecodes::_putstatic: field(true, true); break;
    case Bytecodes::_getfield: field(false, false); break;
    case Bytecodes::_putfield: field(false, true); break;
    case Bytecodes::_invokevirtual: case Bytecodes::_invokespecial: case Bytecodes::_invokestatic:
    case Bytecodes::_invokeinterface: case Bytecodes::_invokedynamic: invoke(); break;

    case Bytecodes::_new: allocate(); break;
    case Bytecodes::_newarray: case Bytecodes::_anewarray: allocate_array(); break;
    case Bytecodes::_multianewarray: {
      int dimensions = *at(_bci + 3), result = temp(A);
      write_state(_bci, true);
      get(0);
      i32(dimensions);
      call(help_multianewarray);
      tee(result);
      op(op_i32_eqz);
      check_allocated();
      for (int i = 0; i < dimensions; i++) pop();
      after_safepoint();
      get(result);
      push(A, true);
      break;
    }
    case Bytecodes::_arraylength: {
      null_check(0);
      int length = array_length(peek(0));
      pop();
      get(length);
      push(I);
      break;
    }
    case Bytecodes::_checkcast: check_cast(false); break;
    case Bytecodes::_instanceof: check_cast(true); break;
    case Bytecodes::_monitorenter: monitor(true); break;
    case Bytecodes::_monitorexit: monitor(false); break;
    default: fail(Bytecodes::name(c));
  }
  #undef BASE
}

// Both are around the same kind of body, which has the frame in local 0 and
// leaves a WasmJit::Result.

// A CompiledLoop.
void WasmCompiler::finish_loop(Code& body) {
  get(0);
  access(op_i32_load, in_bytes(byte_offset_of(BytecodeInterpreter, _thread)));
  set(_thread);
  load_stack_base();
  op(op_block);
  op(wasm_type[I]);
  _body_at = _code.length();
  _code.add_all(body);
  op(op_end);
  op(op_end);
}

// A CompiledCall. It builds the frame, as InterpreterFrame::build does, but
// writes no more of it than it has to, see finish_frames and jit_finish_call. The
// bcp and the stack pointer are written before anyone looks at the frame.
void WasmCompiler::finish_method(Code& body) {
  #define STATE(field) in_bytes(byte_offset_of(BytecodeInterpreter, field))
  const int state = (int) sizeof(BytecodeInterpreter), parameters = _method->size_of_parameters();
  const int extra = (_method->max_locals() - parameters) * wordSize;
  const int monitor = _method->is_synchronized() ? frame::interpreter_frame_monitor_size() * wordSize : 0;
  const int stack_bytes = _method->max_stack() * wordSize;
  const int top_frame = in_bytes(JavaThread::top_zero_frame_offset());
  // From the frame up to the caller's arguments.
  const int up = state + 2 * wordSize + extra;
  // What the engine's quickly made code takes at most for the call: all the
  // locals, what is on the wasm stack, and what is called in between. The frame
  // is made large enough for that, see ZeroStack::native_ratio. A callee's frame
  // begins on this one's expression stack, so that does not count.
  const int native_bytes = (_locals.length() + 24) * 8 + 200;
  if (native_bytes > ZeroStack::most_native_bytes) {
    fail("too many variables");
    return;
  }
  const int padding = MAX2(0, align_up(native_bytes / ZeroStack::native_ratio, wordSize) - up);
  const int frame_bytes = up + padding + monitor + stack_bytes;
  AtomicAccess::store(&_entry->frame_words, frame_bytes / wordSize);
  // Monitors come and go, so with them everything is in the frame.
  const bool all = _method->has_monitors();
  int sp = new_local(I), mirror = new_local(I);
  // The caller's expression stack, with the arguments on top.
  get(0);
  access(op_i32_load, STATE(_stack));
  i32(wordSize);
  op(op_i32_add);
  set(sp);
  // No room, or other code than this: the slow way.
  i32(&JvmtiExport::_redefinition_count);
  access(op_i32_load, 0);
  get(sp);
  get(0);
  access(op_i32_load, STATE(_thread));
  tee(_thread);
  access(op_i32_load, in_bytes(JavaThread::zero_stack_offset()) + in_bytes(ZeroStack::limit_offset()));
  op(op_i32_sub);
  i32(frame_bytes);
  op(op_i32_lt_s);
  op(op_i32_or);
  op(op_if);
  op(0x40);
  get(0);
  get(1);
  call(help_call_any);
  op(op_return);
  op(op_end);

  get(sp);
  i32(up);
  op(op_i32_sub);
  set(0);
  int at = 0;
  for (; at + 8 <= extra; at += 8) {
    get(0);
    i64(0);
    access(op_i64_store, next_frame_offset + wordSize + at);
  }
  if (at < extra) {
    get(0);
    i32(0);
    access(op_i32_store, next_frame_offset + wordSize + at);
  }
  get(0);
  get(_thread);
  access(op_i32_load, top_frame);
  access(op_i32_store, next_frame_offset);
  get(0);
  i32(FrameType::unfinished | (all ? FrameType::has_all : 0) | (padding / wordSize) << FrameType::padding_shift);
  access(op_i32_store, state);
  get(0);
  get(_thread);
  access(op_i32_store, STATE(_thread));
  get(0);
  i32(_method);
  access(op_i32_store, STATE(_method));
  get(_thread);
  get(0);
  i32(next_frame_offset);
  op(op_i32_add);
  access(op_i32_store, top_frame);
  if (all) {
    get(0);
    get(0);
    i32(up + (parameters - 1) * wordSize);
    op(op_i32_add);
    access(op_i32_store, STATE(_locals));
    get(0);
    i32(_method->method_holder());
    access(op_i32_load, in_bytes(Klass::java_mirror_offset()));
    access(op_i32_load, 0);
    tee(mirror);
    access(op_i32_store, STATE(_mirror));
    get(0);
    i32(0);
    access(op_i32_store, STATE(_oop_temp));
    const int below[][2] = {
      { STATE(_self_link), 0 }, { STATE(_monitor_base), padding }, { STATE(_stack_base), padding + monitor },
      { STATE(_stack_limit), padding + monitor + stack_bytes + wordSize }
    };
    for (int i = 0; i < 4; i++) {
      get(0);
      get(0);
      i32(below[i][1]);
      op(op_i32_sub);
      access(op_i32_store, below[i][0]);
    }
  }
  if (monitor != 0) {
    get(0);
    i32(padding + monitor);
    op(op_i32_sub);
    if (_method->is_static()) {
      get(mirror);
    } else {
      get(0);
      access(op_i32_load, locals_offset(0));
    }
    access(op_i32_store, in_bytes(BasicObjectLock::obj_offset()));
  }
  get(0);
  i32(padding + monitor + (_method->max_stack() + 2) * wordSize);
  op(op_i32_sub);
  set(_sb);

  op(op_block);
  op(wasm_type[I]);
  if (monitor != 0) {
    get(0);
    i32(0);
    call(help_lock_method);
    tee(sp);
    op(op_if);
    op(0x40);
    get(sp);
    i32(1);
    op(op_i32_and);  // WasmJit::exception or resume
    op_index(op_br, 1);
    op(op_end);
  }
  _body_at = _code.length();
  _code.add_all(body);
  op(op_end);
  tee(1);
  i32(WasmJit::returned);
  op(op_i32_eq);
  op(op_if);
  op(wasm_type[I]);
  // return_value has taken the frame away.
  i32(0);
  op(op_else);
  get(0);
  get(1);
  call(help_finish_call);
  op(op_end);
  op(op_end);
  #undef STATE
}

bool WasmCompiler::compile() {
  if (_size > max_code_size) return fail("too large");
  if (!find_blocks() || !order_blocks()) return false;
  int max_locals = _method->max_locals() + 1;
  _stack_local.fill((_method->max_stack() + 2 + inline_stack) * type_count, 0);
  _java_local.fill((max_locals + 1) * type_count, -1);
  _thread = new_local(I);
  _sb = new_local(I);

  _labels.add(end_label);
  // Once to learn each block's stack and variables, then for good.
  for (int i = 0; i < _order.length() && !failed(); i++) {
    start_block(_order[i]);
    emit_block(_order[i]);
    finish_block(_order[i]);
  }
  if (failed()) return false;
  solve();
  _code.clear();
  _own_calls.clear();
  int root = _order[0];
  _available = _blocks[root].vars.in;
  load_variables(_available);
  load_lengths(_blocks[root].lengths.in);
  emit_tree(root);
  op(op_unreachable);
  if (failed()) return false;

  Code body, function;
  body.add_all(_code);
  _code.clear();
  const int own_calls = _own_calls.length();
  if (_entry->bci == 0) finish_method(body); else finish_loop(body);
  guarantee(_own_calls.length() == own_calls, "only the body has them");
  if (failed()) return false;

  int groups = 0;
  Code locals;
  for (int i = 0; i < _locals.length(); ) {
    int n = 1;
    while (i + n < _locals.length() && _locals[i + n] == _locals[i]) n++;
    locals.unsigned_leb(n);
    locals.add(_locals[i]);
    groups++;
    i += n;
  }
  function.unsigned_leb(groups);
  function.add_all(locals);
  const int moved = function.length() + _body_at;
  function.add_all(_code);
  for (int i = 0; i < own_calls; i++) _own_calls[i] += moved;
  if (failed()) return false;
  os::free(_entry->own_calls);
  _entry->own_call_count = own_calls;
  _entry->own_calls = _own_calls.give_away();
  os::free(_entry->bytes);
  _entry->length = function.length();
  _entry->bytes = function.give_away();
  return true;
}

// ---- modules --------------------------------------------------------------

// The functions of some entries, each put into the entry's slot of the thread's
// table when the module is instantiated.
static void build_module(Code& module, WasmEntry** entries, int count) {
  static const byte_t magic[] = { 0, 'a', 's', 'm', 1, 0, 0, 0 };
  Code content;
  module.bytes(magic, 8);
  content.bytes(signatures, sizeof(signatures));
  module.section(1, content);
  content.clear();
  // The memory: shared, at most 4 GB. The table.
  static const byte_t imports[] = { 2, 1, 'e', 1, 'm', 2, 3, 0, 0x80, 0x80, 0x04, 1, 'e', 1, 't', 1, 0x70, 0, 0 };
  content.bytes(imports, sizeof(imports));
  module.section(2, content);
  content.clear();
  content.unsigned_leb(count);
  for (int i = 0; i < count; i++) content.add(sig_ii_i);
  module.section(3, content);
  content.clear();
  Code segments;
  int segment_count = 0;
  for (int i = 0; i < count; segment_count++) {
    int n = 1;
    while (i + n < count && entries[i + n]->index == entries[i]->index + n) n++;
    segments.add(0);  // active, for the first table
    segments.add(op_i32_const);
    segments.signed_leb(entries[i]->index);
    segments.add(op_end);
    segments.unsigned_leb(n);
    for (int j = 0; j < n; j++) segments.unsigned_leb(i + j);
    i += n;
  }
  content.unsigned_leb(segment_count);
  content.add_all(segments);
  module.section(9, content);
  content.clear();
  content.unsigned_leb(count);
  for (int i = 0; i < count; i++) {
    WasmEntry* entry = entries[i];
    content.unsigned_leb(entry->length);
    int start = content.length();
    content.bytes(entry->bytes, entry->length);
    for (int j = 0; j < entry->own_call_count; j++) {
      for (int k = 0; k < 5; k++) content[start + entry->own_calls[j] + k] = ((i >> (7 * k)) & 0x7f) | (k < 4 ? 0x80 : 0);
    }
  }
  module.section(10, content);
  if (!PrintWasmJIT) return;
  // For a profiler.
  ResourceMark rm;
  Code names;
  names.unsigned_leb(count);
  for (int i = 0; i < count; i++) {
    const char* name = entries[i]->method->external_name();
    int length = MIN2((int) strlen(name), 200);
    names.unsigned_leb(i);
    names.unsigned_leb(length + 2);
    names.bytes(name, length);
    names.bytes(entries[i]->bci == 0 ? " g" : " l", 2);
  }
  content.clear();
  content.add(4);
  content.bytes("name", 4);
  content.section(1, names);
  module.section(0, content);
}

// ---- entries --------------------------------------------------------------

static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static const int max_entries = 48000;
// A thread takes some 0.1 us for each slot when it first gets to compiled code.
// So it fills these, which most programs need no more than, and the others when
// it gets there: by call_far.
static const int near_entries = 8192;
static int table_start = 0;
static int entry_count = 0;              // slots that were ever used
static WasmEntry* entries[max_entries];  // by slot; null once released
static thread_local int thread_slots = 0;  // that it has filled, or installed code in
alignas(uint32_t) static thread_local byte_t installed[max_entries / 8];  // a bit for each slot, a word for a block
// Entries that go into one module together, once there are as many. An engine
// takes some 18 KB for each module that lives, however small, and one that all
// threads install, being the same bytes, only once.
static const int block_entries = 32;
static thread_local byte_t whole[(max_entries / block_entries + 7) / 8];  // a bit for each block this thread has
static thread_local byte_t alone[max_entries / block_entries];  // of each block: how many it took one by one since
static thread_local bool untidy = false;      // it has modules that are not blocks
static thread_local jlong last_install = 0;

static inline bool has_bit(const byte_t* bits, int i) { return (bits[i >> 3] >> (i & 7)) & 1; }

class Locker {
 public:
  Locker() { pthread_mutex_lock(&lock); }
  ~Locker() { pthread_mutex_unlock(&lock); }
};

// ---- slots of code that is gone --------------------------------------------

// The slot of a method that was unloaded, or compiled again, gets another method's
// code. Three things have to be over by then:
// - A thread may have read the slot's number and be about to call it. It gets to no
//   safepoint in between.
// - Its own table has the old code there, which it would run for the new method. Only
//   the thread itself can write to its table. After each safepoint every thread, however
//   long it was blocked or in a native, has its poll armed and disarms it before it runs
//   Java again; there it puts install_and_run into the slots that were released
//   (WasmJit::after_safepoint).
// - A frame may still be running the old code. That needs no slot: the engine keeps
//   a function that is on a stack, and its module, whatever the table holds.
// So a slot may be used again once a whole safepoint has passed since its release. The
// table's references are the last ones to a module, which the engine frees after that.

// What was released, in order. It is written at safepoints, or with the lock.
static const unsigned released_size = 64 * K;  // more than may wait, being all slots
static uint16_t released[released_size];
static volatile unsigned released_count = 0;
static thread_local unsigned taken_back = 0;   // how many of them this thread has looked at

// Those before `ripe` are free. Those from there to `ripening` are once the count of
// safepoints is `ripe_at`.
static unsigned ripe = 0, ripening = 0;
static uint64_t ripe_at = 0;
static uint32_t free_bits[max_entries / 32];
static int free_count = 0, first_free = 0;     // no word of free_bits before that has a bit

static void release_slot(int slot) {
  entries[slot] = nullptr;
  unsigned count = released_count;
  released[count % released_size] = (uint16_t) slot;
  AtomicAccess::release_store(&released_count, count + 1);
}

static bool has_free_slot() {
  uint64_t safepoints = AtomicAccess::load((volatile uint64_t*) SafepointSynchronize::safepoint_counter_addr());
  if (ripe != ripening && safepoints >= ripe_at) {
    for (; ripe != ripening; ripe++) {
      int slot = released[ripe % released_size];
      free_bits[slot / 32] |= 1u << (slot % 32);
      first_free = MIN2(first_free, slot / 32);
      free_count++;
    }
  }
  if (ripe == ripening && released_count != ripe) {
    ripening = released_count;
    // The count is odd while there is a safepoint. One that threads are coming back
    // from already may not be the one that counts: some have looked before now.
    ripe_at = ((safepoints + 1) | 1) + 1;
  }
  if (free_count > 0 || entry_count < max_entries) return true;
  static bool told = false;
  if (!told && ripe == ripening) {
    told = true;
    warning("%d methods and loops are compiled, and there is no place for more: others are interpreted until classes are unloaded", max_entries);
  }
  return false;
}

// Only after has_free_slot has said so, with the lock held since. The lowest one: near ones are
// called without a detour, and blocks get full.
static int take_slot() {
  if (free_count == 0) {
    int slot = entry_count;
    AtomicAccess::release_store(&entry_count, slot + 1);
    return slot;
  }
  while (free_bits[first_free] == 0) first_free++;
  int bit = count_trailing_zeros(free_bits[first_free]);
  free_bits[first_free] &= ~(1u << bit);
  free_count--;
  return first_free * 32 + bit;
}

static int install_and_run(interpreterState istate, int what);

void WasmJit::after_safepoint() {
  unsigned count = AtomicAccess::load_acquire(&released_count);
  if (count == taken_back) return;
  const unsigned from = taken_back;
  taken_back = count;
  if (thread_slots == 0) return;
  if (count - from <= released_size / 2) {
    int first = 0, length = 0;  // neighbours, written at once
    for (unsigned i = from; i != count; i++) {
      int slot = released[i % released_size];
      if (!has_bit(installed, slot)) continue;
      installed[slot >> 3] &= ~(1 << (slot & 7));
      int block = slot / block_entries;
      if (((uint32_t*) installed)[block] == 0) {
        whole[block >> 3] &= ~(1 << (block & 7));
        alone[block] = 0;
      }
      if (length > 0 && slot == first + length) {
        length++;
      } else if (length > 0 && slot == first - 1) {
        first--;
        length++;
      } else {
        if (length > 0) WasmJitHost::put(table_start + first, length, (void*) ::install_and_run);
        first = slot;
        length = 1;
      }
    }
    if (length > 0) WasmJitHost::put(table_start + first, length, (void*) ::install_and_run);
    // Not written over while they were read.
    if (AtomicAccess::load_acquire(&released_count) - from <= released_size) return;
  }
  // It was away for so long that the list no longer has all: it begins anew.
  WasmJitHost::put(table_start, thread_slots, (void*) ::install_and_run);
  memset(installed, 0, sizeof(installed));
  memset(whole, 0, sizeof(whole));
  memset(alone, 0, sizeof(alone));
  untidy = false;
}

// ---- the engine's own memory ------------------------------------------------

// When the engine has none for a module, the thread interprets for a while: nothing is
// wrong with the method, for this thread or another.
static thread_local jlong no_room_until = 0;

static bool no_room() {
  if (no_room_until == 0) return false;
  if (os::javaTimeNanos() < no_room_until) return true;
  no_room_until = 0;
  return false;
}

static void found_no_room() { no_room_until = os::javaTimeNanos() + NANOSECS_PER_SEC; }

// ---- Java's own memory ----------------------------------------------------------

// The compiler takes memory only where there is plenty: all of Java has the same, and the virtual
// machine ends when a few bytes for a lock or a class are not there. This is more than the largest
// method and a module of 32 others took together (notes/jit.md). Asked and given back at once.
static const size_t memory_to_leave = 4 * M;

static bool memory_left() {
  void* volatile block = ::malloc(memory_to_leave);
  ::free(block);
  return block != nullptr;
}

// Until when nothing is compiled, there having been too little. With the lock held.
static jlong no_memory_until = 0;

static bool has_memory() {
  if (no_memory_until != 0 && os::javaTimeNanos() < no_memory_until) return false;
  no_memory_until = memory_left() ? 0 : os::javaTimeNanos() + 100 * NANOSECS_PER_MILLISEC;
  return no_memory_until == 0;
}

// ---- installing ---------------------------------------------------------------

static WasmEntry* find_entry(Method* method, int bci) {
  WasmEntry* e = AtomicAccess::load_acquire(method->wasm_entries_addr());
  while (e != nullptr && e->bci != bci) e = e->next;
  return e;
}

enum Installed { install_done, install_gone, install_refused, install_no_room, install_no_memory };

// Gone: none of these slots has code now.
static Installed install(int first, int count) {
  int slots[block_entries];
  int found = 0;
  Code module;
  {
    // Entries go at safepoints only, which this thread is not at.
    Locker locker;
    WasmEntry* wanted[block_entries];
    for (int i = first; i < first + count; i++) {
      if (entries[i] == nullptr || entries[i]->index != table_start + i) continue;
      // An entry gets another slot when it is compiled again, maybe before this is over.
      slots[found] = i;
      wanted[found++] = entries[i];
    }
    if (found == 0) return install_gone;
    // One alone is small. Many are only quicker, and one by one they may fit.
    if (found > 1 && !memory_left()) return install_no_memory;
    lists_short = false;
    build_module(module, wanted, found);
    if (lists_short) return install_no_memory;
  }
  WasmJitHost::Answer answer = WasmJitHost::install(module.data(), module.length());
  if (answer == WasmJitHost::no_room) {
    found_no_room();
    return install_no_room;
  }
  if (answer != WasmJitHost::installed) return install_refused;
  untidy = true;
  last_install = os::javaTimeNanos();
  for (int i = 0; i < found; i++) installed[slots[i] >> 3] |= 1 << (slots[i] & 7);
  return install_done;
}

// Whether the block is full, and this thread has it now and did not before.
static bool install_block(int block) {
  int first = block * block_entries;
  if (first + block_entries > AtomicAccess::load(&entry_count) || has_bit(whole, block)) return false;
  if (install(first, block_entries) != install_done) return false;
  whole[block >> 3] |= 1 << (block & 7);
  alone[block] = 0;
  return true;
}

// Methods are compiled one by one, and whoever waits for one takes it in a module
// of its own. When their block has become full it takes the place of those, which
// the engine drops once no thread has them. The engine begins anew then with what
// it found out about this thread's code: so only of a thread that is about to
// wait, has taken nothing for a while, and a few at a time. A block whose methods
// go and make way for others is made again once it has as many modules beside it.
static const jlong tidy_after = 5 * NANOSECS_PER_SEC;
static const int most_at_once = 4, most_alone = 8;

void WasmJit::before_wait() {
  if (!untidy || os::javaTimeNanos() - last_install < tidy_after) return;
  const jlong last = last_install;
  int full = AtomicAccess::load(&entry_count) / block_entries, done = 0;
  for (int block = 0; block < full; block++) {
    if (((uint32_t*) installed)[block] == 0) continue;
    if (has_bit(whole, block)) {
      if (alone[block] < most_alone) continue;
      whole[block >> 3] &= ~(1 << (block & 7));
    }
    if (done++ == most_at_once) {
      last_install = last;
      return;
    }
    install_block(block);
  }
  untidy = false;
}

// Gives the slot, or 0 if this thread cannot call the code now.
static int install(Method* method, int bci) {
  WasmEntry* entry = find_entry(method, bci);
  // The method's way to be called can be seen before what it leads to.
  if (entry == nullptr) return 0;
  int index = AtomicAccess::load_acquire(&entry->index);
  if (index <= 0 || no_room()) return 0;
  int slot = index - table_start;
  // A thread that comes late takes what others have compiled in blocks: an
  // engine takes 32 functions in little more time than one. A block has the
  // same bytes for every thread, which lets the engine keep what it made.
  for (int size = block_entries; size > 1; size >>= 1) {
    int first = slot & ~(size - 1);
    if (first + size > AtomicAccess::load(&entry_count)) continue;
    bool any = false;
    for (int i = first; i < first + size; i++) any |= has_bit(installed, i);
    if (any) continue;
    bool done = size == block_entries ? install_block(slot / block_entries) : install(first, size) == install_done;
    if (done && has_bit(installed, slot)) return index;
  }
  Installed result = install(slot, 1);
  if (result == install_done) {
    byte_t& count = alone[slot / block_entries];
    if (count < most_alone) count++;
    return index;
  }
  if (result == install_no_memory) found_no_room();
  if (result != install_refused) return 0;  // no room, or the method was compiled again meanwhile
  Locker locker;
  if (entry->index != index) return 0;
  if (PrintWasmJIT) {
    ResourceMark rm;
    tty->print_cr("wasm jit: not valid: %s @%d", method->external_name(), place_of(bci));
  }
  // Once more without what is copied from other methods, which is where a mistake is likely:
  // enter and enter_loop compile what has so many exits. Then it is given up.
  entry->index = entry->no_copies ? -1 : 0;
  if (!entry->no_copies) entry->exits = WasmJITRecompileExits;
  entry->no_copies = true;
  release_slot(slot);
  if (bci == 0) method->set_wasm_call(WasmJit::default_call());
  return 0;
}

// In the slot of code that this thread does not have yet: a CompiledCall and a
// CompiledLoop, told apart by the second argument, which no method's address is
// as low as the bci of a loop is.
static int install_and_run(interpreterState istate, int what) {
  if ((unsigned) what < 64 * K) {
    int index = install(istate->method(), what);
    return index == 0 ? (int) WasmJit::resume : ((CompiledLoop) index)(istate, what);
  }
  Method* callee = (Method*) (intptr_t) what;
  int index = install(callee, 0);
  return ((CompiledCall) (index == 0 ? WasmJit::default_call() : (void*) index))(istate, callee);
}

// Now, and nothing later: more slots are had once every other thread has them too.
// Those for libffi's calls come first, since a thread's table holds all below the
// highest that it uses.
static bool reserve_table(bool for_code) {
  if (!WasmJitHost::available()) return false;
  int first = WasmJitHost::reserve(most_call_types + (for_code ? max_entries : 0));
  if (first == 0) return false;
  orivon_call_slots(first, most_call_types);
  table_start = first + most_call_types;
  return true;
}

static const int calls_before_code = 20000;

static bool fill_slots(int slots) {
  if (no_room()) return false;
  jlong start = PrintWasmJIT ? os::javaTimeNanos() : 0;
  if (table_start > 0 && WasmJitHost::fill(table_start + thread_slots, slots - thread_slots, (void*) install_and_run)) {
    thread_slots = slots;
  } else {
    found_no_room();
  }
  if (PrintWasmJIT) tty->print_cr("wasm jit: a thread has %d slots after %d us", thread_slots, (int) ((os::javaTimeNanos() - start) / 1000));
  return thread_slots >= slots;
}

// Whether this thread may call the slot. Not at first: a thread that takes what
// others have compiled is busy with it for as long as ten thousand calls take
// in the interpreter, and a server's thread is often over by then. `calls` is
// what the interpreter did for this one: a loop has gone round many times.
static bool has_slot(int index, int calls) {
  static thread_local int interpreted = 0;
  int slot = index - table_start;
  if (slot < thread_slots) return !no_room();
  if (interpreted < calls_before_code && (interpreted += calls) < calls_before_code) return false;
  return fill_slots(slot < near_entries ? near_entries : max_entries);
}

// How code calls a method whose slot is not among the near ones.
static int call_far(interpreterState istate, Method* callee) {
  WasmEntry* entry = find_entry(callee, 0);
  int index = entry == nullptr ? 0 : AtomicAccess::load_acquire(&entry->index);
  if (index <= 0 || !has_slot(index)) return jit_call_any(istate, callee);
  return ((CompiledCall) index)(istate, callee);
}

// Nothing is said about the method: it is asked for again after as many calls. Code that it
// has already is ordinary code until then: jit_call_any would not make room for its frame
// otherwise, and enter come back to that code, round and round.
static void not_now(Method* method, WasmEntry* entry) {
  *method->wasm_calls_addr() = 0;
  *method->wasm_loops_addr() = 0;
  // One that has no code, its first having been refused, would never be asked for again.
  if (entry != nullptr && entry->index != 0) entry->exits = 0;
}

// For code that is due to be made again, unless another thread has done that by now: its
// place would be written over, and each call take the long way for good.
static void call_by_default(Method* method, WasmEntry* entry) {
  Locker locker;
  if (entry->exits >= WasmJITRecompileExits) method->set_wasm_call(WasmJit::default_call());
}

static void compile(Method* method, int bci) {
  // The compiler is recursive itself. Later, when less is going on.
  if (!ZeroStack::native_stack_has(160 * K)) return not_now(method, find_entry(method, bci));
  Locker locker;
  WasmEntry* entry = find_entry(method, bci);
  if (entry != nullptr && entry->index != 0 && entry->exits < WasmJITRecompileExits) {
    return;  // another thread was here
  }
  // The debugger may go, and classes with compiled methods too.
  if (JvmtiExport::can_post_interpreter_events() || !has_free_slot() || !has_memory()) return not_now(method, entry);
  if (entry == nullptr) {
    entry = (WasmEntry*) os::malloc(sizeof(WasmEntry), mtCompiler);
    if (entry == nullptr) return not_now(method, entry);
    memset(entry, 0, sizeof(WasmEntry));
    entry->bci = bci;
    entry->method = method;
    // The method's own entry comes first, for enter().
    WasmEntry* first = method->wasm_entries();
    if (bci != 0 && first != nullptr && first->bci == 0) {
      entry->next = first->next;
      AtomicAccess::release_store(&first->next, entry);
    } else {
      entry->next = first;
      AtomicAccess::release_store(method->wasm_entries_addr(), entry);
    }
  }
  jlong start = PrintWasmJIT ? os::javaTimeNanos() : 0;
  WasmCallCache* const caches = entry->caches;
  lists_short = false;
  WasmCompiler compiler(method, entry);
  bool done = compiler.compile();
  if (lists_short) {
    // Others took what was there. Nothing is known about the method.
    while (entry->caches != caches) {
      WasmCallCache* cache = entry->caches;
      entry->caches = cache->next;
      os::free(cache);
    }
    no_memory_until = os::javaTimeNanos() + 100 * NANOSECS_PER_MILLISEC;
    not_now(method, entry);
    if (entry->index == 0) entry->exits = WasmJITRecompileExits;  // for enter and enter_loop, which ask again then
  } else if (done) {
    entry->compiles++;
    // What is new in the program makes better code, but some methods leave theirs however
    // often they are compiled. So the price doubles from the fourth time on.
    entry->exits = entry->compiles < 4 ? 0 : (int) -MIN2((jlong) WasmJITRecompileExits << MIN2(entry->compiles - 3, 24), (jlong) max_jint);
    // The engine keeps the code of before for the threads that are in it.
    if (entry->index > 0) release_slot(entry->index - table_start);
    int slot = take_slot();
    entries[slot] = entry;
    AtomicAccess::release_store(&entry->index, table_start + slot);
    if (bci == 0) method->set_wasm_call(slot < near_entries ? (void*) (table_start + slot) : (void*) call_far);
  } else {
    entry->exits = min_jint;
    if (entry->index == 0) entry->index = -1;
  }
  if (PrintWasmJIT) {
    ResourceMark rm;
    tty->print_cr("wasm jit: %s @%d, %d bytecodes, %s%d bytes, %d us", method->external_name(), place_of(bci),
                  method->code_size(), done ? "" : compiler.failure(), done ? entry->length : 0,
                  (int) ((os::javaTimeNanos() - start) / 1000));
  }
}

bool WasmJit::enter(Method* method, JavaThread* thread) {
  // Code has the addresses of other methods, and parts of them. When a class
  // has been redefined, all is left to the interpreter.
  if (JvmtiExport::has_redefined_a_class()) return false;
  WasmEntry* entry = method->wasm_entries();
  if (entry == nullptr || entry->bci != 0) {
    if (++*method->wasm_calls_addr() < WasmJITCallThreshold) return false;
    if (no_room()) return false;
    compile(method, 0);
    entry = find_entry(method, 0);
    if (entry == nullptr) return false;
  } else if (entry->exits >= WasmJITRecompileExits &&
             (entry->index != 0 || ++*method->wasm_calls_addr() >= WasmJITCallThreshold)) {
    // One without code was refused, or found no memory: not_now makes it wait again.
    compile(method, 0);
  }
  int index = AtomicAccess::load_acquire(&entry->index);
  if (index <= 0 || !has_slot(index)) return false;

  // What a CompiledCall looks at of its caller.
  alignas(BytecodeInterpreter) char state[sizeof(BytecodeInterpreter)];
  interpreterState caller = (interpreterState) state;
  ZeroStack* stack = thread->zero_stack();
  intptr_t* arguments = stack->sp();
  caller->set_thread(thread);
  caller->set_stack(arguments - 1);
  // Not after the call: an old method that is over may be gone then.
  const int parameters = method->size_of_parameters(), result = type2size[method->result_type()];
  ((CompiledCall) index)(caller, method);
  stack->set_sp(arguments + parameters - (thread->has_pending_exception() ? 0 : result));
  return true;
}

int WasmJit::enter_loop(interpreterState istate) {
  Method* method = istate->method();
  int bci = (int) (istate->bcp() - method->code_base());
  if (bci == 0) bci = loop_at_0;
  // The code begins with an empty stack.
  if (istate->stack() != istate->stack_base() - 1 || JvmtiExport::has_redefined_a_class()) {
    *method->wasm_loops_addr() = 0;
    return -1;
  }
  WasmEntry* entry = find_entry(method, bci);
  if (entry == nullptr || entry->exits >= WasmJITRecompileExits) {
    compile(method, bci);
    entry = find_entry(method, bci);
  }
  // Read once. Other threads in this loop may compile it again or give it up between two reads:
  // the second one would call a place that has_slot never saw, or none.
  const int index = entry == nullptr ? 0 : AtomicAccess::load_acquire(&entry->index);
  if (index <= 0 || !has_slot(index, WasmJITLoopThreshold)) {
    *method->wasm_loops_addr() = 0;  // not again so soon
    return -1;
  }
  int result = ((CompiledLoop) index)(istate, bci);
  // The interpreter keeps the anchor and the stack's end while it runs, compiled
  // code does not.
  ready(istate->thread());
  istate->thread()->set_last_Java_frame();
  return result;
}

int WasmJit::_unloads = 0;

void WasmJit::release(Method* method) {
  Locker locker;
  _unloads++;
  WasmEntry* e = method->wasm_entries();
  method->set_wasm_entries(nullptr);
  method->set_wasm_call(default_call());
  while (e != nullptr) {
    WasmEntry* next = e->next;
    if (e->index > 0) release_slot(e->index - table_start);
    os::free(e->bytes);
    os::free(e->own_calls);
    while (e->caches != nullptr) {
      WasmCallCache* cache = e->caches;
      e->caches = cache->next;
      os::free(cache);
    }
    os::free(e);
    e = next;
  }
}
