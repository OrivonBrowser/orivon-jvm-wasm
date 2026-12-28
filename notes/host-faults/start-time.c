// Host fault: kernel/vfs/made/machine.ts works bootTime out again at each read, and exec resets the start time: the start time of one process changes.
// Java knows a process by number and start time: ProcessHandle.destroy then does nothing, now and then. Linux: 'start times seen: 1'.
// The start time in /proc/<pid>/stat of a child read again and again, over the exec that jspawnhelper does: one value on Linux.
#include <fcntl.h>
#include <spawn.h>
#include <stdio.h>
#include <string.h>
#include <sys/wait.h>
#include <unistd.h>
#include <signal.h>
extern char **environ;
static long long start(int pid) { char n[40], b[1000]; snprintf(n, 40, "/proc/%d/stat", pid); FILE *f = fopen(n, "r"); if (!f) return -1; int k = fread(b, 1, 999, f); fclose(f); b[k] = 0; long long s = -2; char *p = strrchr(b, ')'); if (p) sscanf(p + 1, " %*c %*d %*d %*d %*d %*d %*u %*u %*u %*u %*u %*u %*u %*d %*d %*d %*d %*d %*d %lld", &s); return s; }
int main(int c, char **v) { if (c > 1) { usleep(200000); execl("/bin/sleep", "sleep", "2", (char *)0); return 9; }
  pid_t p; char *a[] = {v[0], "x", 0}; if (posix_spawn(&p, v[0], 0, 0, a, environ)) return 1; long long seen[100]; int n = 0; for (int i = 0; i < 300; i++) { long long s = start(p); if (!n || seen[n - 1] != s) seen[n++] = s; usleep(3000); }
  printf("start times seen: %d", n); for (int i = 1; i < n && i < 9; i++) printf(" %+lld", seen[i] - seen[0]); printf("\n"); kill(p, 9); waitpid(p, 0, 0); }
