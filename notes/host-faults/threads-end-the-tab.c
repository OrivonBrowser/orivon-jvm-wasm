// On Linux, with Chromium's sandbox on, a program that holds some 330 threads ends the tab, where pthread_create should answer EAGAIN: the host allows
// 512 (LIMITS.threads), and up to 800 by the resources grant (threadCeiling, kernel/family-resources.ts).
// Linux prints `made 500`. In Node too. In a tab it dies after `up 320`, three runs of three (orivon-shim 0.14.1, a computer of 15 GB).
// Cause: the sandbox holds the tab's process to RLIMIT_DATA, 8 GB, which counts private writable memory touched or not. Each Worker's thread has a stack of
// 8 MB by the C library's default (`ulimit -s`), of which some 40 KB are touched, and maps some 7 MB more. threadCeiling counts only 6 MB for each, against
// deviceMemory. The page cannot read the limit, so the host has to count: the program's memory, the threads of every program of the tab, and a base.
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t changed = PTHREAD_COND_INITIALIZER;
static int up, go;
static void *run(void *arg) {
  pthread_mutex_lock(&lock);
  up++; pthread_cond_broadcast(&changed);
  while (!go) pthread_cond_wait(&changed, &lock);
  pthread_mutex_unlock(&lock);
  return arg;
}

int main(void) {
  static pthread_t all[500];
  int made = 0, error = 0;
  while (made < 500 && !(error = pthread_create(&all[made], NULL, run, NULL))) {
    made++;
    if (made % 20 == 0) {
      pthread_mutex_lock(&lock);
      while (up < made) pthread_cond_wait(&changed, &lock);
      pthread_mutex_unlock(&lock);
      fprintf(stderr, "up %d\n", made);
    }
  }
  pthread_mutex_lock(&lock); go = 1; pthread_cond_broadcast(&changed); pthread_mutex_unlock(&lock);
  for (int i = 0; i < made; i++) pthread_join(all[i], NULL);
  if (error) printf("made %d, then %s\n", made, strerror(error)); else printf("made %d\n", made);
  return 0;
}
