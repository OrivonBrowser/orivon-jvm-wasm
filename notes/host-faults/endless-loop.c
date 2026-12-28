// The compiler of the kit 0.1.1 (clang 21), not the C library: at -O2 a loop with no end that only stores to plain memory is taken for
// one that ends, and what stands after it runs. C keeps such a loop (`for (;;)`: its condition is a constant). On Linux, gcc and clang 18
// at -O2, this program with two arguments prints nothing and never ends. Built by `orivon-cc -O2` it prints "ok" and ends with 0;
// at -O1, or with -fno-finite-loops, it never ends. A program that waits this way with a `volatile` or a call in the loop is not affected.
#include <stdio.h>
#include <stdlib.h>

int main(int argc, char **argv) {
  char *m = malloc(100);
  if (m == (char *)-1) { puts("failed"); return 3; }
  if (argc > 2) for (;;) for (int i = 0; i < 50; i++) m[i] = 'c';
  puts("ok");
  return 0;
}
