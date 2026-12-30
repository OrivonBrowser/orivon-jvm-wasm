/*
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation. The project designates this
 * file as subject to the "Classpath" exception as provided in the LICENSE
 * file that accompanied this code.
 */

// Calls of C functions whose type is known only as the program runs: what libffi
// (java.lang.foreign, JNI with float or double, JNA) asks the C library for.
//
// The host's own way makes each call on a new stack of the engine, which the
// engine keeps until it collects garbage: in a tab a program got some 33,000
// calls and then hung. So this takes the place of the C library's function
// (--wrap in port/build.sh; scripts/jni-lib.sh for a library with its own
// libffi; a second definition of the name would lose in a pic program). For
// each type it makes a small module whose function loads the arguments, calls,
// and stores the result: no JavaScript in between, and no other stack.

#include <errno.h>
#include <pthread.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <wasix/call_dynamic.h>
#include <wasix/reflection.h>

#define ORV(name) extern "C" __attribute__((import_module("orivon_32v1"), import_name(#name)))
ORV(code_install) int orivon_code_install(const void* bytes, int length, const unsigned* imports, int import_count,
                                          const unsigned* slots, int slot_count);
#undef ORV

namespace {

typedef void (*Caller)(uintptr_t function, const void* values, void* results);

enum { most_types = 1024,  // most_call_types in wasmJitHost.hpp
       most_parameters = 64, remembered = 64 };

struct Type {
  unsigned slot;  // in every thread's table; each thread puts its own function there
  unsigned short values_size, results_size;
  unsigned char parameters, results;
  unsigned char kinds[most_parameters + 1];
};

// What all threads know. A type stays once it is there.
Type* types[most_types];
int type_count = 0;
int first_slot = 0, slot_count = 0;
pthread_mutex_t types_lock = PTHREAD_MUTEX_INITIALIZER;

// What this thread has: the types whose function is in its table, and the types
// of the functions it called last.
struct Mine {
  unsigned char installed[most_types / 8];
  struct { uintptr_t function; int type; } called[remembered];
};
thread_local Mine mine;

const unsigned char kind_size[] = { 4, 8, 4, 8, 16 };             // i32 i64 f32 f64 v128
const unsigned char kind_code[] = { 0x7f, 0x7e, 0x7d, 0x7c, 0x7b };

struct Bytes {
  unsigned char at[64 + most_parameters * 12];
  int length = 0;
  void put(int value) { at[length++] = (unsigned char) value; }
  void put(const unsigned char* from, int count) { memcpy(at + length, from, count); length += count; }
  void leb(unsigned value) {
    do { put((value & 0x7f) | (value > 0x7f ? 0x80 : 0)); value >>= 7; } while (value != 0);
  }
  // A number of two bytes, written once what it counts is there.
  int later() { length += 2; return length; }
  void count_from(int start) {
    int size = length - start;
    at[start - 2] = (size & 0x7f) | 0x80;
    at[start - 1] = size >> 7;
  }
  void access(int scalar, int kind, unsigned offset) {
    if (kind == 4) { put(0xfd); put(scalar == 0x28 ? 0 : 11); } else put(scalar + kind);
    put(0);
    leb(offset);
  }
};

// Apart from the call itself, as is all that a call seldom does: what it keeps
// on the stack would be there again at each level where C and Java call each other.
__attribute__((noinline)) bool install(const Type* type) {
  Bytes code;
  static const unsigned char head[] = { 0, 'a', 's', 'm', 1, 0, 0, 0, 1 };
  code.put(head, sizeof(head));
  int section = code.later();
  code.put(2);
  code.put(0x60);
  code.leb(type->parameters);
  for (int i = 0; i < type->parameters; i++) code.put(kind_code[type->kinds[i]]);
  code.put(type->results);
  if (type->results == 1) code.put(kind_code[type->kinds[type->parameters]]);
  static const unsigned char rest[] = {
    0x60, 3, 0x7f, 0x7f, 0x7f, 0
  };
  code.put(rest, sizeof(rest));
  code.count_from(section);
  static const unsigned char middle[] = {
    2, 19, 2, 1, 'e', 1, 'm', 2, 3, 0, 0x80, 0x80, 0x04, 1, 'e', 1, 't', 1, 0x70, 0, 0,  // the memory, the table
    3, 2, 1, 1,
    7, 5, 1, 1, '0', 0, 0,
    10
  };
  code.put(middle, sizeof(middle));
  section = code.later();
  code.put(1);
  int body = code.later();
  code.put(type->results);
  if (type->results == 1) { code.put(1); code.put(kind_code[type->kinds[type->parameters]]); }
  unsigned offset = 0;
  for (int i = 0; i < type->parameters; i++) {
    code.put(0x20); code.put(1);
    code.access(0x28, type->kinds[i], offset);
    offset += kind_size[type->kinds[i]];
  }
  code.put(0x20); code.put(0);
  code.put(0x11); code.put(0); code.put(0);
  if (type->results == 1) {
    code.put(0x21); code.put(3);
    code.put(0x20); code.put(2);
    code.put(0x20); code.put(3);
    code.access(0x36, type->kinds[type->parameters], 0);
  }
  code.put(0x0b);
  code.count_from(body);
  code.count_from(section);
  return orivon_code_install(code.at, code.length, nullptr, 0, &type->slot, 1) == 0;
}

// The number of this type, or -1.
int number_of(const unsigned char* parameters, int parameter_count, const unsigned char* results, int result_count) {
  pthread_mutex_lock(&types_lock);
  int number = 0;
  for (; number < type_count; number++) {
    const Type* type = types[number];
    if (type->parameters == parameter_count && type->results == result_count &&
        memcmp(type->kinds, parameters, parameter_count) == 0 &&
        memcmp(type->kinds + parameter_count, results, result_count) == 0) break;
  }
  if (number == type_count) {
    Type* type = number < most_types ? (Type*) calloc(1, sizeof(Type)) : nullptr;
    int slot = type == nullptr || number >= slot_count ? 0 : first_slot + number;
    if (slot > 0) {
      type->slot = slot;
      type->parameters = parameter_count;
      type->results = result_count;
      memcpy(type->kinds, parameters, parameter_count);
      memcpy(type->kinds + parameter_count, results, result_count);
      for (int i = 0; i < parameter_count; i++) type->values_size += kind_size[parameters[i]];
      if (result_count == 1) type->results_size = kind_size[results[0]];
      types[number] = type;
      type_count++;
    } else {
      free(type);
      number = -1;
    }
  }
  pthread_mutex_unlock(&types_lock);
  return number;
}

__attribute__((noinline)) int find_type(uintptr_t function) {
  unsigned char parameters[most_parameters], results[1];
  wasix_reflection_result_t told;
  if (wasix_reflect_signature((wasix_function_pointer_t) function, parameters, sizeof(parameters),
                              results, sizeof(results), &told) != 0) return -1;
  int number = number_of(parameters, told.arguments, results, told.results);
  if (number < 0) return -1;
  if ((mine.installed[number / 8] & (1 << (number % 8))) == 0) {
    if (!install(types[number])) return -1;
    mine.installed[number / 8] |= 1 << (number % 8);
  }
  // A closure's slot may hold one of another type the next time.
  if (told.cacheable) {
    auto& last = mine.called[function % remembered];
    last.function = function;
    last.type = number;
  }
  return number;
}

inline int type_of(uintptr_t function) {
  auto& last = mine.called[function % remembered];
  return last.function == function ? last.type : find_type(function);
}

}

// HotSpot reserves them as it starts, while no other thread runs: each more would wait
// until all have heard of it.
extern "C" void orivon_call_slots(int first, int count) {
  first_slot = first;
  slot_count = count;
}

extern "C" __attribute__((visibility("default"), used))
int __wrap_wasix_call_dynamic(wasix_function_pointer_t function, void* values, size_t values_size,
                       void* results, size_t results_size, bool strict) {
  int saved = errno;
  int number = type_of((uintptr_t) function);
  // With fewer or more values than the function takes, the host knows what to do.
  if (number >= 0 && types[number]->values_size == values_size && types[number]->results_size == results_size) {
    errno = saved;
    ((Caller) (uintptr_t) types[number]->slot)((uintptr_t) function, values, results);
    return 0;
  }
  int error = __wasi_call_dynamic(function, (uint8_t*) values, values_size, (uint8_t*) results, results_size,
                                  strict ? __WASI_BOOL_TRUE : __WASI_BOOL_FALSE);
  errno = error == 0 ? saved : error;
  return error == 0 ? 0 : -1;
}
