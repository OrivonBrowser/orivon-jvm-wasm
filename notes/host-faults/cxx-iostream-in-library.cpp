/* A C++ library's streams work once when the program that loads it uses iostreams too: every later std::ostringstream is bad.
 *   F="-fPIC -O2"; ORIVON_BUILD=pic orivon-c++ -shared $F -DLIB cxx-iostream-in-library.cpp -o libl.so -lc++ -lc++abi -lunwind
 *   ORIVON_BUILD=pic orivon-c++ $F cxx-iostream-in-library.cpp -o m.wasm -lc++ -lc++abi         # run beside libl.so
 * Linux (g++ -static-libstdc++ for both, -rdynamic for the program): "lib [42] good 1" four times.
 * Host: "lib [42] good 1", then "lib [] good 0" three times. A C program loading the same library: all four right. */
#include <sstream>
#include <cstdio>
#ifdef LIB
extern "C" void step() { std::ostringstream o; o << 42; printf("lib [%s] good %d\n", o.str().c_str(), o.good()); fflush(stdout); }
#else
#include <dlfcn.h>
int main() {
    std::ostringstream mine; mine << 1 << 2.5;
    void *h = dlopen("./libl.so", RTLD_NOW); if (!h) { puts(dlerror()); return 1; }
    void (*step)() = (void (*)())dlsym(h, "step");
    for (int i = 0; i < 4; i++) step();
}
#endif
