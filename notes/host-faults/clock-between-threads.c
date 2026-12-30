// CLOCK_MONOTONIC must not go back from one thread to another: a thread reads the largest time any thread has seen, then the clock.
// Linux and Node: "went back 0 times, by 0 ns at most". In a page: over 100,000 times, by 5 to 10 microseconds. Each Worker counts from a
// performance.timeOrigin of its own, and those of one page do not agree (src/shim/wasix, clock_time_get).
// orivon-cc -O2 -pthread clock-between-threads.c -o clock.wasm
#include <pthread.h>
#include <stdatomic.h>
#include <stdio.h>
#include <time.h>

static _Atomic long long last, back, most;

static long long now(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1000000000LL + t.tv_nsec;
}

static void raise_to(_Atomic long long *what, long long value) {
    long long old = *what;
    while (old < value && !atomic_compare_exchange_weak(what, &old, value)) { }
}

static void *watch(void *arg) {
    (void) arg;
    for (int i = 0; i < 300000; i++) {
        long long before = last, t = now();
        if (t < before) {
            back++;
            raise_to(&most, before - t);
        }
        raise_to(&last, t);
    }
    return 0;
}

int main(void) {
    pthread_t threads[4];
    last = now();
    for (int i = 0; i < 4; i++) pthread_create(&threads[i], 0, watch, 0);
    for (int i = 0; i < 4; i++) pthread_join(threads[i], 0);
    printf("went back %lld times, by %lld ns at most\n", back, most);
    return 0;
}
