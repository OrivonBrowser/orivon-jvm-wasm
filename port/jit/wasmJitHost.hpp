/*
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation. The project designates this
 * file as subject to the "Classpath" exception as provided in the LICENSE
 * file that accompanied this code.
 */
#ifndef CPU_ZERO_WASMJITHOST_HPP
#define CPU_ZERO_WASMJITHOST_HPP

#include "memory/allStatic.hpp"

// What the host does for code made while the program runs (INTERFACES.md, J1).
class WasmJitHost : AllStatic {
 public:
  // Without this no other function here may be called: a host that lacks the
  // calls ends the program at the first one.
  static bool available();

  // Slots with the same numbers in every thread's function table. Gives the
  // first, or 0. May wait for the other threads.
  static int reserve(int count);

  // Puts one function, of type (int, int) -> int, in slots of the calling thread's
  // table that nothing is in yet.
  static bool fill(int first, int count, void* function);

  // Makes a module from the bytes for the calling thread. It imports the memory
  // as "e" "m" and the thread's function table as "e" "t", where it puts its
  // functions itself: into slots that hold ones of the same type, or what the
  // host remembers of a slot's type would be wrong.
  static bool install(const unsigned char* bytes, int length);
};

#endif // CPU_ZERO_WASMJITHOST_HPP
