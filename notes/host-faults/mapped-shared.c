// Mended by the C library's patch 1421 with a host that answers 10025 to 10029; a program built with kit 0.1.0 still has it.
// Host/library fault: what is stored in a shared mapping of a file is seen by no read of the file before msync or munmap, and is lost when the program ends without either. Linux (this program run twice, the second time with an argument): "read: hello", "mapped: HEllo", "later: HEllo"; here "read: ", "mapped: HEllo", "later: HE". Around it: patch 0205.
#include <fcntl.h>
#include <stdlib.h>
#include <stdio.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>
int main(int c, char **v) { char b[8] = {0}; int f = open("/tmp/m", O_RDWR | O_CREAT, 0644);
  if (c > 1) { pread(f, b, 5, 0); printf("later: %s\n", b); return 0; }
  ftruncate(f, 65536); char *m = mmap(0, 65536, PROT_READ | PROT_WRITE, MAP_SHARED, f, 0); strcpy(m, "hello");
  pread(f, b, 5, 0); printf("read: %s\n", b); pwrite(f, "HE", 2, 0); printf("mapped: %.5s\n", m); fflush(stdout); if (c == 1) exit(0); }
