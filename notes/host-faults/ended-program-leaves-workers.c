// In a tab whose computer is busy, a program with threads that has ended leaves some of its Workers running in the page for good. Nothing is printed: a page
// starts this one 20 times, one after the other (`child_process.spawn`, `inPage`), and the threads of the tab's process are counted (`ls /proc/<pid>/task`).
// On Linux nothing is left of a program that ended. In a tab with other work on all cores, threads of the tab after start 1, 5, 10, 15 and 20: `sleep` 17 33 43 60 62,
// then `wait` in the same page 64 70 76 87 105, then `compute` 117 123 149 154 151; eight seconds later 147. Nothing of them computes.
//
// Cause: src/shim/worker/runtime-spawn-wasix.ts, LINGER_MS = 100. As its comment says, the browser ends the Workers a Worker has told to end only while that Worker lives, and
// 100 ms are not enough where the threads of the page get no processor. With 6,000 in its place the same page stays at 13. What would do: each of the pool's Workers told to
// close itself (a message, `self.close()`) and heard to have done so (or `navigator.locks`: each holds a lock of its own, which the browser gives back when it is gone) before the program's
// own Worker closes, with a bound of some seconds instead of 100 ms; and `endLater` of the page (worker/end-later.ts, 1,000 ms) no sooner than that.
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

static const char *how;
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t never = PTHREAD_COND_INITIALIZER;
static volatile unsigned x;
static void *run(void *arg) {
  if (!strcmp(how, "sleep")) sleep(1000);
  if (!strcmp(how, "wait")) { pthread_mutex_lock(&lock); for (;;) pthread_cond_wait(&never, &lock); }
  if (!strcmp(how, "compute")) for (;;) x++;
  return arg;
}

int main(int argc, char **argv) {
  how = argc > 1 ? argv[1] : "sleep";
  memset(malloc(64 << 20), 1, 64 << 20);
  pthread_t all[12];
  for (int i = 0; i < 12; i++) pthread_create(&all[i], NULL, run, NULL);
  usleep(300000);
  return 0;
}
