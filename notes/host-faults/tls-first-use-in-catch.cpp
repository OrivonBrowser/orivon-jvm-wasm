// A fault of the compiler (clang 21 of the orivon-wasix kit, both builds), not of the host: the first use of a
// thread_local with a destructor, when it is inside a catch block, traps with "unreachable". The call that registers the
// destructor (__cxa_thread_atexit) is emitted without the handler's "funclet" mark, and the backend drops it as
// unreachable. The kit 0.1.1 leaves that clean-up of the backend out (-mllvm -disable-cleanups) and prints Linux's lines. With the kit 0.1.0 the same
// flag helps; -fno-c++-static-destructors avoids it too, at the price of those destructors never running.
//
//   orivon-c++ -O2 tls-first-use-in-catch.cpp -o t.wasm && wasix-run t.wasm
//
// Linux (g++ -O2) prints:
//   abc
//   dtor
#include <cstdio>
struct D {
	const char *s = "";
	D() {}
	~D() { puts("dtor"); }
};
static thread_local D d;

int main() {
	try { throw 1; }
	catch (int) { d.s = "abc"; }
	puts(d.s);
}
