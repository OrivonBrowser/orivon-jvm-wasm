// Small reads and writes of a file: each call costs a round trip to the host. Linux does 20000 of each in tens of milliseconds.
// One 4-core machine, Node: 664 and 2910 ms on orivon-shim 0.14.1, 529 and 716 ms on 0.15.0, 20 to 30 microseconds a call.
#include <fcntl.h>
#include <stdio.h>
#include <time.h>
#include <unistd.h>

static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec * 1e3 + t.tv_nsec / 1e6; }

int main(void) {
    char buf[100] = {0}; int n = 20000, i;
    int fd = open("small-file-io.bin", O_RDWR | O_CREAT | O_TRUNC, 0600);
    if (fd < 0) return perror("open"), 1;
    double t = now();
    for (i = 0; i < n; i++) if (write(fd, buf, sizeof buf) != sizeof buf) return perror("write"), 1;
    printf("%d writes of 100 bytes: %.0f ms\n", n, now() - t);
    t = now();
    for (i = 0; i < n; i++) if (lseek(fd, (off_t)((i * 7919) % n) * 100, SEEK_SET) < 0 || read(fd, buf, 8) != 8) return perror("read"), 1;
    printf("%d seeks and reads of 8 bytes: %.0f ms\n", n, now() - t);
    return close(fd);
}
