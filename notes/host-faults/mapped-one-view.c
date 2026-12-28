// Not mendable without an MMU: with the C library's patch 1421 the second mmap(MAP_FIXED) fails with ENOMEM and a line, and nothing is replaced.
// The same range of a file mapped shared twice, then one of the two mapped over. Linux keeps the other, and prints
//   two addresses: 1, the first holds: file
// The C library gives both mappings one address, so what replaces the second replaces the first.
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>
int main(void) {
  int fd = open("/tmp/one-view", O_RDWR | O_CREAT | O_TRUNC, 0644);
  ftruncate(fd, 65536);
  pwrite(fd, "file", 4, 0);
  char *a = mmap(0, 65536, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0), *b = mmap(0, 65536, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0);
  mmap(b, 65536, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS | MAP_FIXED, -1, 0);
  strcpy(b, "other");
  printf("two addresses: %d, the first holds: %s\n", a != b, a);
  return 0;
}
