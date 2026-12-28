// Mended by the C library's patch 1421 with a host that answers 10025 to 10029; a program built with kit 0.1.0 still has it.
// A program closes the descriptors it did not open, as many do, while a file is mapped shared. Linux keeps the mapping, prints
//   the other file holds: other
// The C library keeps a mapping's file at a descriptor of its own from 512 on. Once closed, the number may be another file's,
// and munmap writes the mapping into that one.
#define _GNU_SOURCE
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>
int main(void) {
  int fd = open("/tmp/held-mapped", O_RDWR | O_CREAT | O_TRUNC, 0644);
  ftruncate(fd, 65536);
  char *m = mmap(0, 65536, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0), b[16] = "";
  strcpy(m, "mapped");
  closefrom(3);
  int other = open("/tmp/held-other", O_RDWR | O_CREAT | O_TRUNC, 0644);
  write(other, "other", 6);
  while (dup(other) < 512) continue;
  munmap(m, 65536);
  pread(other, b, 15, 0);
  printf("the other file holds: %s\n", b);
  return 0;
}
