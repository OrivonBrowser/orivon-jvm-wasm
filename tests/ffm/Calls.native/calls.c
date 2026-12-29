#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <stdarg.h>
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#define ID(k, t) t id_##k(t x) { return x; } t call_##k(t (*f)(t), t x) { return f(x); }
ID(b, signed char) ID(s, short) ID(c, unsigned short) ID(z, bool) ID(f, float) ID(l, long long) ID(d, double)
long long call_wide(long long (*f)(signed char, short, unsigned short, int, long long, float, double, bool, void *), long long i) {
    return f((signed char)(i * 3), (short)(i * -7), (unsigned short)(i * 11), (int)(i * 100003), i * 5000000029LL, i * 0.5f, i * 0.125, i & 1, (char *)0 + i * 8);
}
double call_sum20(double (*f)(int, double, int, double, int, double, long long, float, long long, float, int, double, signed char, short, int, long long, double, float, int, long long), int i) {
    return f(i, i + .5, -i, i * 2.5, 3, 4.5, 1LL << 40, 1.5f, -(1LL << 50), -2.5f, 5, 6.5, -7, -8, 9, 10, 11.5, 12.5f, 13, 14);
}
void call_v(void (*f)(int), int x) { f(x); }
void *call_p(void *(*f)(void *), void *p) { return f(p); }
int apply(int (*f)(int), int x) { return f(x); }
int apply_ptr(int (*f)(void *), void *p) { return f(p); }
static int cmp_wrap(const void *a, const void *b, void *f) { return ((int (*)(const void *, const void *))f)(a, b); }
static __thread void *cmp_f;
static int cmp_plain(const void *a, const void *b) { return ((int (*)(const void *, const void *))cmp_f)(a, b); }
void sort_ints(int *v, int n, void *f) { cmp_f = f; qsort(v, n, sizeof *v, cmp_plain); }
struct job { int (*f)(int); int n; long long sum; };
static void *run(void *p) { struct job *j = p; for (int i = 0; i < j->n; i++) j->sum += j->f(i); return 0; }
long long apply_on_threads(int (*f)(int), int threads, int n) {
    pthread_t t[16]; struct job j[16]; long long s = 0;
    for (int k = 0; k < threads; k++) { j[k] = (struct job){f, n, 0}; if (pthread_create(&t[k], 0, run, &j[k])) return -1; }
    for (int k = 0; k < threads; k++) { pthread_join(t[k], 0); s += j[k].sum; }
    return s;
}
int recurse_c(int n, int (*f)(int)) { return f(n); }
double sum_va(const char *types, ...) {
    va_list ap; va_start(ap, types); double s = 0;
    for (; *types; types++) {
        if (*types == 'i') s += va_arg(ap, int);
        else if (*types == 'l') s += va_arg(ap, long long);
        else if (*types == 'd') s += va_arg(ap, double);
        else s += strlen(va_arg(ap, char *));
    }
    va_end(ap); return s;
}
void flush_all(void) { fflush(NULL); }
int set_errno(int e) { errno = e; return e / 2; }
int open_it(const char *p) { return open(p, O_RDONLY); }
const char *error_text(int e) { return strerror(e); }
long long sum_ints(const int *v, int n) { long long s = 0; for (int i = 0; i < n; i++) s += v[i]; return s; }
void fill_ints(int *v, int n) { for (int i = 0; i < n; i++) v[i] += i; }
