// Bytes a program is told it wrote on a full disk: on Linux as many as the file holds, here up to 5 ms of byte-wise writes more
// (late-writes.ts of the host), the next call that writes, syncs or closes then says ENOSPC. The file holds the beginning of what was written on both.
// full: writes bytes till the disk is full, then says what the file holds.
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>
int main(void) { static char b[300000]; int fd = open("f", O_CREAT | O_TRUNC | O_RDWR, 0644), fill = open("fill", O_CREAT | O_WRONLY, 0644); static char z[4096]; for (int i = 0; i < 12; i++) write(fill, z, 4096);
  long n = 0; char c; for (;; n++) { c = 'a' + n % 26; if (write(fd, &c, 1) != 1) break; if (n > 200000) return 9; }
  int e = errno; struct stat s; fstat(fd, &s); printf("told %s; the file is %s, told of %s bytes than it holds\n", e == ENOSPC ? "ENOSPC" : strerror(e), s.st_size > 0 ? "there" : "empty", n > s.st_size ? "more" : n == s.st_size ? "no more" : "fewer"); fprintf(stderr, "said %ld, holds %ld\n", n, (long)s.st_size);
  long r = pread(fd, b, sizeof b, 0), bad = 0; for (long i = 0; i < r; i++) if (b[i] != 'a' + i % 26) bad++; printf("wrong bytes %ld, length read %s\n", bad, r == s.st_size ? "right" : "wrong");
  unlink("fill"); close(fill); printf("sync %d close %d\n", fsync(fd), close(fd)); return 0; }
