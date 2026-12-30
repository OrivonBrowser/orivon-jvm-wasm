/* In a tab, each write to a pipe the page reads costs milliseconds: 5000 writes of 94 bytes take 20 s in Orivon (public main,
 * orivon-shim 0.14.1) and 1.4 s for 20000 in Node on the same host; Linux: under 10 ms into a pipe. Java writes once for
 * each print call, as on a computer, so a program that prints 10,000 lines takes half a minute or more.
 * Build: orivon-cc -O2 stdout-small-writes.c -o w.wasm. Run it with a pipe for stdout, read as fast as it comes. */
#include <stdio.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
int main (void) {
  char line[94]; memset(line, 'x', sizeof line); line[93] = '\n';
  struct timespec a, b; clock_gettime(CLOCK_MONOTONIC, &a);
  for (int i = 0; i < 5000; i++) if (write(1, line, sizeof line) != sizeof line) return 1;
  clock_gettime(CLOCK_MONOTONIC, &b);
  fprintf(stderr, "5000 writes in %ld ms\n", (long) ((b.tv_sec - a.tv_sec) * 1000 + (b.tv_nsec - a.tv_nsec) / 1000000));
  return 0;
}
