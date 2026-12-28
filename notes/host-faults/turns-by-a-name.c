// Three of these at once on one folder: `mkdir d; touch d/token; for p in 1 2 3; do (cd d; turns <how> 300 $p) & done; wait; cat d/count`, <how> 0 a file made
// with O_EXCL, 1 a folder made, 2 a file renamed. Linux: 00000900 each time. The host with blocks held of a file (ca7728c4c): 00000899 now and then.
// turns <how> <n>: adds one to a number in `count` n times, its digits written one by one, taking turns with other programs by a name.
#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>
int main(int c, char **v) { int how = atoi(v[1]), n = atoi(v[2]); int fd = open("count", O_RDWR | O_CREAT, 0644); char me[32]; sprintf(me, "me.%s", v[3]); close(open(me, O_CREAT | O_RDWR, 0644));
  for (int i = 0; i < n; i++) { char b[16] = {0}; int f;
    for (;;) { if (how == 0 && (f = open("lock", O_CREAT | O_EXCL | O_WRONLY, 0644)) >= 0) { close(f); break; } if (how == 1 && !mkdir("lock", 0755)) break; if (how == 2 && !rename("token", me)) break; if (how == 3 && !link(me, "lock")) break; struct timespec t = {0, 1000000}; nanosleep(&t, 0); }
    int r = how == 4 ? 0 : fd; long k = 0; if (i % 2) { r = open("count", O_RDONLY); } if (pread(r, b, 9, 0) > 0) k = atol(b); if (r != fd) close(r); sprintf(b, "%08ld", k + 1); for (int j = 0; j < 8; j++) pwrite(fd, b + j, 1, j);
    if (how == 0 || how == 3) unlink("lock"); if (how == 1) rmdir("lock"); if (how == 2) rename(me, "token"); }
  return 0; }
