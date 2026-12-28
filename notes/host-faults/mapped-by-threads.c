// Mended in the C library (its patch 1420): malloc took memory that another thread's mmap grew the memory by. malloc-beside-mmap.c is the cause, small.
// Seeds of random maps, unmaps, moves and MAP_FIXED by four threads, each with files and memory of its own, beside malloc. Linux prints "0 bad".
// Here 2 to 5 runs in 100 end by SIGSEGV inside malloc, and about 1 in 150 leaves another mapping's bytes in a file. The same with one
// thread never does, and it is so on the host of b0d14d87b too. It needs neither MAP_FIXED nor mremap. Not made smaller. Run: --dir <folder with this as /program.wasm> 0 150
#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <spawn.h>
#include <signal.h>
#include <sys/mman.h>
#include <sys/resource.h>
#include <sys/wait.h>
#include <sys/stat.h>
#include <unistd.h>
#define P 65536
#define N 6
extern char **environ;
static const char *names[2] = {"/tmp/fuzz-a","/tmp/fuzz-b"};
#ifdef __wasm__
#define THREADLOCAL _Thread_local
#else
#define THREADLOCAL _Thread_local
#endif
typedef struct { char *at; int pages, f, ro; } map_t;   /* a page run of file f, or -1 anonymous */
static unsigned rnd(unsigned *s) { *s = *s * 1103515245u + 12345u; return (*s >> 16) & 0x7fff; }
static void reuse(unsigned *s) { void *k[24]; int n = 0; for (int i = 0; i < 24; i++) { size_t z = P * (1 + rnd(s) % 5); void *p = i & 1 ? malloc(z) : mmap(0, z, 3, MAP_PRIVATE|MAP_ANON, -1, 0); if (p && p != MAP_FAILED) memset(p, 'X', z), k[n++] = p; if (i & 1 && rnd(s) % 2) { n--; free(p); } } }
static int trace;
static void work(unsigned seed, int steps, int cut, int who) {
  unsigned *s = &seed; map_t m[40]; int n = 0; int fd[2];
  for (int i = 0; i < 2; i++) { char nm[40]; sprintf(nm, "%s%d", names[i], who); fd[i] = open(nm, O_RDWR); }
  for (int i = 0; i < steps; i++) {
    int op = rnd(s) % 16, k = n ? rnd(s) % n : 0;
    if (trace) { printf("%d: op %d on %d", i, op, k); if (n) printf(" (file %d, %d pages at %p)", m[k].f, m[k].pages, m[k].at); puts(""); fflush(stdout); }
    if (op < 3 && n < 30) { int f = rnd(s) % 2, off = rnd(s) % N, pages = 1 + rnd(s) % (N - off); int ro = rnd(s) % 6 == 0; char *a = mmap(0, pages*P, ro ? PROT_READ : 3, MAP_SHARED, fd[f], off*P); if (a == MAP_FAILED) continue; int o = 0; for (int j = 0; j < n; j++) if (a < m[j].at + m[j].pages*P && m[j].at < a + pages*P) o = 1; if (o) munmap(a, pages*P); else m[n++] = (map_t){a, pages, f, ro}; continue; }
    if (!n) continue;
    map_t *c = &m[k];
    struct stat st; 
    if (op < 6) { if (!c->ro && c->f >= 0) { fstat(fd[c->f], &st);
#ifndef __wasm__
      continue; /* a page past the end is a fault there */
#endif
      int at = rnd(s) * 2 % (c->pages * P); memset(c->at + at, c->f ? 'b' : 'a', 1 + rnd(s) % 200 % (c->pages*P-at)); } continue; }
    int from = rnd(s) % c->pages, len = 1 + rnd(s) % (c->pages - from);
    if (op == 6) { msync(c->at + from*P, len*P, MS_SYNC); }
    else if (op == 7 || op == 8) { munmap(c->at + from*P, len*P); map_t o = *c; m[k] = m[--n]; if (from) m[n++] = (map_t){o.at, from, o.f, o.ro}; if (from + len < o.pages) m[n++] = (map_t){o.at + (from+len)*P, o.pages-from-len, o.f, o.ro}; }
    else if (op == 9) { munmap(c->at, c->pages*P); m[k] = m[--n]; }
    else if (op == 10) { mprotect(c->at + from*P, len*P, PROT_READ); if (rnd(s) & 1) mprotect(c->at + from*P, len*P, c->ro ? PROT_READ : 3); else c->ro = 1; }
    else if (op == 11) { int to = 1 + rnd(s) % 7; char *z = 0; if (rnd(s) & 1) { z = mmap(0, to*P, 3, MAP_PRIVATE|MAP_ANON, -1, 0); } char *a = z ? mremap(c->at, c->pages*P, to*P, 3, z) : mremap(c->at, c->pages*P, to*P, MREMAP_MAYMOVE); if (a != MAP_FAILED) { c->at = a; c->pages = to; } else { if (trace) printf("mremap %s\n", strerror(errno)); munmap(c->at, c->pages*P); m[k] = m[--n]; } }
    else if (op == 12) { int f = (int)(rnd(s) % 3) - 1; char *a = mmap(c->at + from*P, len*P, 3, f < 0 ? MAP_PRIVATE|MAP_ANON|MAP_FIXED : MAP_SHARED|MAP_FIXED, f < 0 ? -1 : fd[f], 0); if (a == MAP_FAILED) continue; map_t o = *c; m[k] = m[--n]; if (from) m[n++] = (map_t){o.at, from, o.f, o.ro}; if (from + len < o.pages) m[n++] = (map_t){o.at + (from+len)*P, o.pages-from-len, o.f, o.ro}; if (f < 0) memset(a, 'X', len*P); else m[n++] = (map_t){a, len, f, 0}; }
    else if (op == 13) reuse(s);
    else if (op == 14 && cut) { int f = rnd(s) % 2; ftruncate(fd[f], (rnd(s) % N) * P + rnd(s) % 5 * 1000); if (rnd(s) & 1) ftruncate(fd[f], N*P); }
    else { char b[4096]; pread(fd[rnd(s)%2], b, 4096, rnd(s)%N*P); }
  }
  reuse(s);
}
static void *thread(void *a) { work((unsigned)(long)a, 60, 1, (long)a % 7); return 0; }
int main(int c, char **v) {
  if (c > 3) { trace = getenv("TR") != 0; unsigned seed = atoi(v[1]); if (*v[2] == 't') { pthread_t t[3]; for (long i = 0; i < 3; i++) pthread_create(t+i, 0, thread, (void*)(long)(seed*7+i+1)); work(seed, 40, 0, 0); _exit(0); } work(seed, 60, seed & 1, 0); if (seed % 5 == 0) raise(SIGKILL); if (seed % 5 == 1) execl("/program.wasm", "x", "end", (char*)0); _exit(0); }
  if (c > 1 && !strcmp(v[1], "end")) return 0;
  int from = c > 1 ? atoi(v[1]) : 0, to = c > 2 ? atoi(v[2]) : 100, bad = 0;
  for (int seed = from; seed < to; seed++) for (int th = 1; th < 2; th++) {
    for (int j = 0; j < 8; j++) { int i = j & 1; char nm[40]; sprintf(nm, "%s%d", names[i], j / 2); int f = open(nm, O_RDWR|O_CREAT|O_TRUNC, 0644); char *b = malloc(N*P); memset(b, i ? 'b' : 'a', N*P); write(f, b, N*P); free(b); close(f); }
    char t[16]; sprintf(t, "%d", seed); char *a[] = {"fuzz", t, th ? "t" : "s", "x", 0}; pid_t p; int st;
    if (posix_spawn(&p, 
#ifdef __wasm__
    "/program.wasm"
#else
    v[0]
#endif
    , 0, 0, a, environ)) { puts("spawn"); return 1; }
    waitpid(p, &st, 0);
    if (st && !(WIFSIGNALED(st) && WTERMSIG(st) == 9)) printf("seed %d%s: status %x\n", seed, a[2], st);
    for (int j = 0; j < 8; j++) { int i = j & 1; char nm[40]; sprintf(nm, "%s%d", names[i], j / 2); int f = open(nm, O_RDONLY); static char b[9*P]; long n = pread(f, b, sizeof b, 0), w = 0, at = -1; for (long k = 0; k < n; k++) if (b[k] && b[k] != (i ? 'b' : 'a')) { if (!w++) at = k; } if (w) bad++, printf("seed %d%s: file %d has %ld bytes that are not its own, from %ld: %c\n", seed, a[2], i, w, at, b[at]); close(f); }
    fflush(stdout);
  }
  printf("%d bad\n", bad); return 0;
}
