/* dlsym of a function not asked for before, while another thread computes and makes no call: it never returns on the host.
 * Linux prints: before / found 1 / end.
 *   cc -rdynamic dlsym-while-another-computes.c -o d -ldl -lpthread && ./d       (ours: a program that loads libraries)
 * The host's `Session.symbol` adds a table slot and waits until every running thread has added it too (dynamic/session.ts, #entry);
 * a thread hears of that in a call of the host alone. */
#include <dlfcn.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdio.h>
#include <unistd.h>

atomic_int stop, busy;
int never_named(int x) { return x + 1; }
static void *compute(void *a) { unsigned i = 0; atomic_store(&busy, 1); while (!atomic_load(&stop)) i++; return (void *)(long)i; }

int main(void) {
  pthread_t t; pthread_create(&t, 0, compute, 0);
  while (!atomic_load(&busy)) usleep(1000);
  puts("before"); fflush(stdout);
  int (*f)(int) = (int (*)(int))dlsym(RTLD_DEFAULT, "never_named");
  printf("found %d\n", f ? f(0) : -1); fflush(stdout);
  atomic_store(&stop, 1); pthread_join(t, 0); puts("end"); return 0;
}
