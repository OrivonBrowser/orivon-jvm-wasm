/* A file that grows is mapped again, larger, while the smaller map of it is still there.
   Linux: every map is given. The library of the compiler kit 0.3.0: ENOMEM from the first size on that does not fit behind the first map, with gigabytes free.
   build: orivon-cc -pthread shared-map-of-a-grown-file.c -o a.wasm     run: node scripts/wasix-run.mjs a.wasm */
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>

int main(void) {
  int file = open("/tmp/grows", O_RDWR | O_CREAT | O_TRUNC, 0600);
  for (size_t size = 1 << 20; size <= 64 << 20; size *= 2) {
    if (ftruncate(file, size) != 0) { perror("ftruncate"); return 1; }
    char* at = mmap(NULL, size, PROT_READ | PROT_WRITE, MAP_SHARED, file, 0);
    if (at == MAP_FAILED) { printf("%zu MiB: %s\n", size >> 20, strerror(errno)); continue; }
    at[size - 1] = 7;
    printf("%zu MiB: mapped\n", size >> 20);
  }
  return 0;
}
