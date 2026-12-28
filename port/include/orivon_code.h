/*
 * WebAssembly a program writes while it runs, installed into its own function table by Orivon's WASIX host.
 *
 * Link the program with -Wl,--growable-table: without it the table has a largest size, and code_slots answers -ENOTSUP
 * (one console line says so). The table is exported by the kit's linker already.
 *
 * Errors are negative errnos as <errno.h> numbers them. Pointers are unsigned and may lie above 2 GB.
 */
#ifndef ORIVON_CODE_H
#define ORIVON_CODE_H

#ifdef __cplusplus
extern "C" {
#endif

#define ORIVON_CODE_IMPORT(name) __attribute__((import_module("orivon_32v1"), import_name(#name)))

/*
 * `count` new table slots, at the same numbers in every thread, present and later: the first number. They hold nothing.
 * It waits until every other thread has made them too, which one that computes without a call does at its next call, so
 * a program reserves what it needs once, at its start.
 */
ORIVON_CODE_IMPORT(code_slots) int orivon_code_slots(int count);

/* Puts `function` in `count` slots of the calling thread's table. A slot holds nothing in a thread that has not done so. */
ORIVON_CODE_IMPORT(code_fill) int orivon_code_fill(int first, int count, void *function);

/*
 * Compiles the module and puts its exports "0", "1", ... into slots[0], slots[1], ... of the calling thread's table. It
 * imports from module "e" alone: "m" the memory (shared, largest size 65536 pages), "t" the table, and functions "0",
 * "1", ..., "<n>" being what this thread's table holds at slot imports[n]. Everything may be freed once it returns.
 *
 * The code is run as it is written: a call_indirect in it needs the callee's exact type, and a loop in it takes no signal.
 */
ORIVON_CODE_IMPORT(code_install) int orivon_code_install(const void *bytes, int length, const unsigned *imports, int import_count,
                                                         const unsigned *slots, int slot_count);

ORIVON_CODE_IMPORT(syscall) long long orivon_code_syscall(int number, long long a, long long b, long long c, long long d, long long e, long long f);

/* Whether this host has the three. On one that has not, a call of any of them ends the program. */
static inline int orivon_code_available(void) {
  long long functions = orivon_code_syscall(1000000, 0, 0, 0, 0, 0, 0);
  return functions >= 0 && (functions & 8) != 0;
}

#ifdef __cplusplus
}
#endif

#endif
