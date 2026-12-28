// Mended by the C library's patch 1421 with a host that answers 10025 to 10029; a program built with kit 0.1.0 still has it.
// A file is made shorter while it is mapped shared, and the mapping is then unmapped. Linux writes nothing past the new end:
//   100 bytes
// The C library writes the whole mapping back at munmap, so the file is its old length again, with its old bytes.
#include <fcntl.h>
#include <stdio.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>
int main(void) {
  int fd = open("/tmp/unmap-past-the-end", O_RDWR | O_CREAT | O_TRUNC, 0644);
  ftruncate(fd, 4 * 65536);
  char *m = mmap(0, 4 * 65536, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0);
  ftruncate(fd, 100);
  munmap(m, 4 * 65536);
  struct stat st;
  fstat(fd, &st);
  printf("%lld bytes\n", (long long)st.st_size);
  return 0;
}
