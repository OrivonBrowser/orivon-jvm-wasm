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

// The slots of the callers that wasmJitCalls.cpp makes, one for each type of C function.
enum { most_call_types = 1024 };
extern "C" void orivon_call_slots(int first, int count);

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
  // table that hold nothing yet, or ones of this type. False: there is no room.
  static bool fill(int first, int count, void* function);

  // The same for few slots, which the thread's table has had already.
  static void put(int first, int count, void* function);

  enum Answer { installed, refused, no_room };

  // Makes a module from the bytes for the calling thread. It imports the memory
  // as "e" "m" and the thread's function table as "e" "t", where it puts its
  // functions itself: into slots that hold ones of the same type, or what the
  // host remembers of a slot's type would be wrong.
  static Answer install(const unsigned char* bytes, int length);
};

// A few calls of the host return only when every thread of the program that runs has
// made one too: a library that is loaded, a symbol that is looked up for the first
// time, a function made for a callback. A thread that computes makes none by itself.
// So each looks at the host whenever it disarms its poll, and WasmJitTicker arms the
// poll of those that compute, 50 times a second: whoever makes such a call, a
// library's own code too, waits for that long and no longer. Between begin() and end()
// they need not wait for the ticker: the polls are armed at once and stay so.
class HostWait : AllStatic {
  static volatile int _pending;
  static volatile int _hurry_until;
 public:
  static void begin();
  static void end();
  static bool pending() { return _pending != 0; }
  // A thread's own, as it disarms its poll: hears what the host has to say. True: it
  // is to come here at its next poll again.
  static bool look();
};

#endif // CPU_ZERO_WASMJITHOST_HPP
