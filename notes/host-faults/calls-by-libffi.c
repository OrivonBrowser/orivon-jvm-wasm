/* In a tab, some 33,000 calls through libffi are all a program gets: then every one of its JavaScript functions throws "Maximum call stack
 * size exceeded", the thread is gone, and nobody is told: the program hangs. In Node it goes on.
 *   gcc -O2 calls-by-libffi.c -o t -lffi && ./t                                            # Linux: 20000 rounds, 220000 calls, done
 *   orivon-cc -O2 calls-by-libffi.c -o t.wasm -lffi                                        # with ORIVON_BUILD=pic too
 * In a tab: "3000 rounds, 33000 calls" is the last line, for DEPTH=0 and DEPTH=10 alike by the number of calls; the tab's process then has
 * 42,000 mappings, and each call added one. ffi_call is the host's call_dynamic. Because the program has contexts (context_switch among its
 * imports) guest/local/dynamic-call.ts makes each call through WebAssembly.promising, and the engine maps a new stack for each, which it
 * gives back only when it collects garbage: a caller that makes none never gets there.
 * Mend: no promising and no JavaScript frame. The import can be a WebAssembly function that asks JavaScript for the caller of this type,
 * then calls it itself, as guardedImport does for ask and wait. And guest/entry.ts drops the promise of runGuest: a failure in there has to
 * reach the kernel, or the program never ends. */
#include <ffi.h>
#include <stdio.h>
#include <stdlib.h>
#include <ucontext.h>
static ffi_cif cif; static ffi_type *types[3] = { &ffi_type_sint32, &ffi_type_sint64, &ffi_type_double };
static long long calls, sum;
static long long down (int n, long long a, double b) {
  long long r = 0; void *v[3]; n--; a++; b += 0.5; v[0] = &n; v[1] = &a; v[2] = &b;
  calls++;
  if (n < 0) return a + (long long) b;
  ffi_call(&cif, FFI_FN(down), &r, v);
  return r + 1;
}
static ucontext_t here, there;
static void elsewhere (void) { }
int main (int c, char **v) {
  int depth = getenv("DEPTH") ? atoi(getenv("DEPTH")) : 10, rounds = getenv("ROUNDS") ? atoi(getenv("ROUNDS")) : 20000;
  setvbuf(stdout, 0, _IONBF, 0);
  if (getenv("CONTEXTS")) { static char stack[65536]; getcontext(&there); there.uc_stack.ss_sp = stack; there.uc_stack.ss_size = sizeof stack; there.uc_link = &here; makecontext(&there, elsewhere, 0); swapcontext(&here, &there); puts("contexts"); }
  ffi_prep_cif(&cif, FFI_DEFAULT_ABI, 3, &ffi_type_sint64, types);
  for (int r = 1; r <= rounds; r++) { sum += down(depth, r, 1.0); if (r % 1000 == 0) printf("%d rounds, %lld calls, %lld\n", r, calls, sum); }
  puts("done"); return 0;
}
