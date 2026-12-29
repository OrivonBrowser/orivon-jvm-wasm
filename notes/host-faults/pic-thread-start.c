/* In a program that loads libraries (built -pic), a thread takes far longer to start than in one that does not, the more
 * the program has in it: the host copies the module's whole record to each new Worker and links the program there.
 *   gcc -O2 -pthread pic-thread-start.c -o t && ./t                        # Linux: 20 threads in under 10 ms
 *   ORIVON_BUILD=pic orivon-cc -O2 -pthread pic-thread-start.c -o t.wasm    # and without ORIVON_BUILD
 * This file, built both ways, in Node: 20 threads 64 ms without ORIVON_BUILD, 3,200 ms with it. java-pic.wasm: 4,600 ms
 * (java.wasm 340 ms, desktop Java 12 ms). */
#include <pthread.h>
#include <stdio.h>
#include <time.h>
/* 32,768 functions of the program's own, exported as a large program's are. */
#define F1(n) int f##n(int x) { return x * 31 + __LINE__; }
#define F8(n) F1(n##0) F1(n##1) F1(n##2) F1(n##3) F1(n##4) F1(n##5) F1(n##6) F1(n##7)
#define F64(n) F8(n##0) F8(n##1) F8(n##2) F8(n##3) F8(n##4) F8(n##5) F8(n##6) F8(n##7)
#define F512(n) F64(n##0) F64(n##1) F64(n##2) F64(n##3) F64(n##4) F64(n##5) F64(n##6) F64(n##7)
#define F4096(n) F512(n##0) F512(n##1) F512(n##2) F512(n##3) F512(n##4) F512(n##5) F512(n##6) F512(n##7)
F4096(a) F4096(b) F4096(c) F4096(d) F4096(e) F4096(f) F4096(g) F4096(h)
static void *nothing(void *a) { return a; }
int main(void) {
    for (int r = 0; r < 3; r++) {
        struct timespec a, b; clock_gettime(CLOCK_MONOTONIC, &a);
        for (int i = 0; i < 20; i++) { pthread_t t; if (pthread_create(&t, NULL, nothing, NULL)) return 1; pthread_join(t, NULL); }
        clock_gettime(CLOCK_MONOTONIC, &b);
        printf("20 threads %ld ms\n", (long) ((b.tv_sec - a.tv_sec) * 1000 + (b.tv_nsec - a.tv_nsec) / 1000000));
    }
    return 0;
}
