/*
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation. The project designates this
 * file as subject to the "Classpath" exception as provided in the LICENSE
 * file that accompanied this code.
 */
#ifndef CPU_ZERO_WASMJIT_HPP
#define CPU_ZERO_WASMJIT_HPP

#include "interpreter/zero/bytecodeInterpreter.hpp"
#include "memory/allStatic.hpp"
#include "runtime/globals.hpp"

class JavaThread;
class Method;
class ResolvedMethodEntry;

// The code of a method, or of a loop in it, as a WebAssembly function. Each
// thread instantiates it, in a module, when it first gets there. The index is a
// slot in every thread's function table.
struct WasmEntry {
  WasmEntry* next;
  Method* method;
  int bci;
  int index;      // 0: not compiled, -1: cannot be
  int exits;      // how often the code met something not resolved in time
  int compiles;
  bool no_copies; // the engine refused its first code: no method is copied into it
  int frame_words;
  unsigned char* bytes;
  int length;
  int* own_calls; // places in the bytes with the function's own number
  int own_call_count;
  struct WasmCallCache* caches;  // of its interface calls
};

// Compiles hot methods and loops to WebAssembly.
//
// The compiled code works on the interpreter's frame. It keeps values in
// wasm locals, and writes what has changed, and its expression stack, to the
// frame before anything that can reach a safepoint. So a garbage
// collection, a stack trace or an exception sees an interpreted frame, and
// the code can return to the interpreter at any bytecode, which is what it
// does for all that is rare.
class WasmJit : AllStatic {
  static int _unloads;

 public:
  enum Result {
    resume    = 0,  // interpret on, from the frame's bcp
    exception = 1,  // there is a pending exception
    returned  = 2   // the result is at the bottom of the expression stack
  };

  static void initialize();

  // Runs a method whose arguments are on the stack, and leaves its result there,
  // or a pending exception. False if the interpreter has to do it.
  static bool enter(Method* method, JavaThread* thread);

  // Runs the loop at the frame's bcp. Gives a Result, or -1 without one.
  static int enter_loop(interpreterState istate);

  static void release(Method* method);

  // Called in the VM by a Java thread that is about to wait.
  static void before_wait();

  // Called by each Java thread after a safepoint and before it runs Java again.
  static void after_safepoint();

  // Has every thread that runs Java get to its poll. And how often that was done,
  // which is every 20 ms.
  static void arm_computing_threads();
  static int ticks();

  // Changes whenever classes are unloaded, or a method is. The interpreter
  // notes the class of a call's receiver together with it.
  static int unloads() { return _unloads; }

  // The interpreter is about to call the guard of a VarHandle, with what says which access
  // it is: notes the method that does it for this handle.
  static void see_access(ResolvedMethodEntry* entry, oop handle, oop descriptor);

  // Math.fma, whose own body goes by BigDecimal: that takes a microsecond compiled and
  // a hundred interpreted.
  static float fmaF(float a, float b, float c);
  static double fmaD(double a, double b, double c);

  // Method::wasm_call for a method that is not compiled.
  static void* default_call();
};

#endif // CPU_ZERO_WASMJIT_HPP
