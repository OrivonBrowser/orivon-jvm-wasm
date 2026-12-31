/* dlclose leaves the library in place: its static data is as it was at the next dlopen. musl does the same, glibc (under desktop
 * Java's usual Linux) unloads. Build: orivon-cc -fPIC -shared -DLIB dlclose-unload.c -o libc1.so; ORIVON_BUILD=pic orivon-cc
 * dlclose-unload.c -o t.wasm; on glibc: gcc -shared -fPIC -DLIB ... and gcc dlclose-unload.c -ldl. Run beside libc1.so.
 * glibc prints "1 1"; the host orivon-shim 0.14.1 prints "1 2", and 0.15.0 prints "1 1" with a library and a program of the kit 0.3.0. */
#ifdef LIB
int count(void) { static int n; return ++n; }
#else
#include <dlfcn.h>
#include <stdio.h>
int main(void) {
    for (int i = 0; i < 2; i++) {
        void *h = dlopen("./libc1.so", RTLD_NOW);
        if (!h) { puts(dlerror()); return 1; }
        printf("%d ", ((int (*)(void))dlsym(h, "count"))());
        dlclose(h);
    }
    puts("");
}
#endif
