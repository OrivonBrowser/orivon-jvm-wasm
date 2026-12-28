// The cause of mapped-by-threads.c, made small, with no file in it: threads that take memory from malloc while others map some.
// Linux prints "0 blocks hold another's bytes". dlmalloc grew the memory in two calls (sys_alloc in malloc.c) and took what lay between for
// its own, so memory another thread's mmap grew in between belonged to both, and each wrote over the other's bytes.
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#define EACH 300
static struct { unsigned char *at; size_t size; } blocks[8][EACH];
static void *mapper(void *n) {
  long who = (long)n;
  for (int i = 0; i < EACH; i++) {
    size_t size = 65536 * (1 + (i * 7 + who) % 3);
    unsigned char *at = mmap(0, size, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
    memset(at, who + 1, size);
    blocks[who][i].at = at, blocks[who][i].size = size;
  }
  return 0;
}
static void *taker(void *n) {
  long who = (long)n;
  for (int i = 0; i < EACH; i++) {
    size_t size = 30000 + (i * 7919 + who * 104729) % 150000;
    unsigned char *at = malloc(size);
    memset(at, who + 1, size);
    blocks[who][i].at = at, blocks[who][i].size = size;
  }
  return 0;
}
int main(void) {
  pthread_t threads[8];
  int wrong = 0;
  for (long i = 0; i < 8; i++) pthread_create(threads + i, 0, i & 1 ? mapper : taker, (void *)i);
  for (int i = 0; i < 8; i++) pthread_join(threads[i], 0);
  for (int who = 0; who < 8; who++)
    for (int i = 0; i < EACH; i++)
      for (size_t k = 0; k < blocks[who][i].size; k++)
        if (blocks[who][i].at[k] != who + 1) { wrong++; break; }
  printf("%d blocks hold another's bytes\n", wrong);
  return 0;
}
