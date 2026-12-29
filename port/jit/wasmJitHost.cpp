/*
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation. The project designates this
 * file as subject to the "Classpath" exception as provided in the LICENSE
 * file that accompanied this code.
 */
#include "utilities/debug.hpp"
#include "utilities/globalDefinitions.hpp"
#include "runtime/atomicAccess.hpp"
#include "runtime/javaThread.inline.hpp"
#include "runtime/os.hpp"
#include "runtime/safepointMechanism.inline.hpp"
#include "wasmJit.hpp"
#include "wasmJitHost.hpp"

#include <errno.h>
#include <wasix/closure.h>

#define ORV(name) extern "C" __attribute__((import_module("orivon_32v1"), import_name(#name)))
ORV(syscall)      int64_t orivon_syscall(int number, int64_t a, int64_t b, int64_t c, int64_t d, int64_t e, int64_t f);
ORV(code_slots)   int orivon_code_slots(int count);
ORV(code_fill)    int orivon_code_fill(int first, int count, void* function);
ORV(code_install) int orivon_code_install(const void* bytes, int length, const unsigned* imports, int import_count,
                                          const unsigned* slots, int slot_count);
#undef ORV

bool WasmJitHost::available() {
  // Orivon's own number, which the C library's syscall() does not pass on. The
  // answer has a bit for each group of functions beside it.
  static const int host_functions = 1000000, code_functions = 8;
  int64_t bits = orivon_syscall(host_functions, 0, 0, 0, 0, 0, 0);
  return bits > 0 && (bits & code_functions) != 0;
}

int WasmJitHost::reserve(int count) {
  int first = orivon_code_slots(count);
  return first > 0 ? first : 0;
}

// Five bytes for a number, so that all of them have their place.
static void put_leb(unsigned char* at, unsigned value) {
  for (int i = 0; i < 5; i++) at[i] = ((value >> (7 * i)) & 0x7f) | (i < 4 ? 0x80 : 0);
}

bool WasmJitHost::fill(int first, int count, void* function) {
  // A thread's table gets reserved slots when they are named here, and the module below names none.
  if (orivon_code_fill(first + count - 1, 1, function) != 0) return false;
  // code_fill sets one slot after the other from JavaScript: 24,000 of them take
  // 2 to 10 ms, table.fill a small part of one. The module does it as it starts.
  unsigned char module[] = {
    0, 'a', 's', 'm', 1, 0, 0, 0,
    1, 10, 2, 0x60, 2, 0x7f, 0x7f, 1, 0x7f, 0x60, 0, 0,                       // types: (i32, i32) -> i32, () -> ()
    2, 15, 2, 1, 'e', 1, 't', 1, 0x70, 0, 0, 1, 'e', 1, '0', 0, 0,            // the table, the function
    3, 2, 1, 1,
    8, 1, 1,                                                                  // the function that starts
    9, 5, 1, 3, 0, 1, 0,                                                      // declares function 0
    10, 21, 1, 19, 0,
    0x41, 0, 0, 0, 0, 0, 0xd2, 0, 0x41, 0, 0, 0, 0, 0, 0xfc, 17, 0, 0x0b      // table.fill(first, function, count)
  };
  const int code = sizeof(module) - 18;
  put_leb(module + code + 1, first);
  put_leb(module + code + 9, count);
  const unsigned imports[] = { (unsigned) (uintptr_t) function };
  return orivon_code_install(module, sizeof(module), imports, 1, nullptr, 0) == 0;
}

void WasmJitHost::put(int first, int count, void* function) {
  int result = orivon_code_fill(first, count, function);
  // What is there belongs to a method that is gone, and another will be called there.
  guarantee(result == 0, "a slot of the function table was not written: %d", result);
}

WasmJitHost::Answer WasmJitHost::install(const unsigned char* bytes, int length) {
  int result = orivon_code_install(bytes, length, nullptr, 0, nullptr, 0);
  return result == 0 ? installed : result == -ENOMEM ? no_room : refused;
}

volatile int HostWait::_pending = 0;
volatile int HostWait::_hurry_until = 0;

// A thread that begins to compute after this has armed the polls hears of it from the ticker.
void HostWait::begin() {
  // One that waits long, for a thread in C code that computes or for a library's
  // constructor, must not keep the others at their polls.
  AtomicAccess::store(&_hurry_until, WasmJit::ticks() + 3);
  AtomicAccess::inc(&_pending);
  // Threads that C code made are no threads of the VM and cannot look through its list.
  if (Thread::current_or_null() == nullptr) return;
  WasmJit::arm_computing_threads();
}

void HostWait::end() { AtomicAccess::dec(&_pending); }

bool HostWait::look() {
  // Asks the kernel nothing: the host answers it in the thread's own Worker, and looks
  // there at what others have for this thread.
  os::naked_yield();
  return pending() && _hurry_until - WasmJit::ticks() > 0;
}

// For the program's dlopen and dlsym, which port/gen_dlfcn.py writes.
extern "C" __attribute__((visibility("default"), used)) void orivon_host_wait(int begins) {
  int saved = errno;
  if (begins != 0) HostWait::begin(); else HostWait::end();
  errno = saved;
}

// libffi's own calls for the functions it makes (port/build.sh has them come here), and
// those of a library that carries a libffi of its own (scripts/jni-lib.sh).
extern "C" {
int __real_wasix_closure_allocate(wasix_function_pointer_t* closure);
int __real_wasix_closure_free(wasix_function_pointer_t closure);
int __real_wasix_closure_prepare(wasix_function_pointer_t function, wasix_function_pointer_t closure,
                                 const wasix_value_type_t* arguments, size_t argument_count,
                                 const wasix_value_type_t* results, size_t result_count, void* data);

#define FOR_LIBRARIES __attribute__((visibility("default"), used))

FOR_LIBRARIES int __wrap_wasix_closure_allocate(wasix_function_pointer_t* closure) {
  orivon_host_wait(1);
  int result = __real_wasix_closure_allocate(closure);
  orivon_host_wait(0);
  return result;
}

FOR_LIBRARIES int __wrap_wasix_closure_free(wasix_function_pointer_t closure) {
  orivon_host_wait(1);
  int result = __real_wasix_closure_free(closure);
  orivon_host_wait(0);
  return result;
}

FOR_LIBRARIES int __wrap_wasix_closure_prepare(wasix_function_pointer_t function, wasix_function_pointer_t closure,
                                               const wasix_value_type_t* arguments, size_t argument_count,
                                               const wasix_value_type_t* results, size_t result_count, void* data) {
  orivon_host_wait(1);
  int result = __real_wasix_closure_prepare(function, closure, arguments, argument_count, results, result_count, data);
  orivon_host_wait(0);
  return result;
}
}
