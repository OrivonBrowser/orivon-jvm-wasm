// Mended by the C library's patch 1421 with a host that answers 10025 to 10029; a program built with kit 0.1.0 still has it.
// Fault of the C library (kit 0.1.0), which the host can only half mend: a program that maps one file shared twice, by windows, and ends without
// msync or munmap loses what it stored after the second mapping. The library shares one descriptor between the two and says nothing when one of
// them goes, so the host stops following both (kernel/shared/copies.ts of orivon-shim): what was stored before the second mapping is kept.
// The mend is the library's: tell the host each mapping's address, length, file and offset at mmap, mremap, mprotect and munmap.
// Around it: msync before the end (patch 0205 does, for Java), or a program that exports __orivon_shared_always, whose memory costs 1.1 to 1.8 times.
// Linux, run twice, the second time with an argument: "first again, second". Here: "first, ".
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>
int main(int c, char **v) { char a[16] = "", b[16] = ""; int f = open("/tmp/mapped-twice", O_RDWR | O_CREAT, 0644);
  if (c > 1) { pread(f, a, 15, 0); pread(f, b, 15, 65536); printf("%s, %s\n", a, b); return 0; }
  ftruncate(f, 131072); char *m = mmap(0, 65536, PROT_READ | PROT_WRITE, MAP_SHARED, f, 0); strcpy(m, "first");
  char *n = mmap(0, 65536, PROT_READ | PROT_WRITE, MAP_SHARED, f, 65536); strcpy(n, "second"); strcpy(m, "first again"); _exit(0); }
