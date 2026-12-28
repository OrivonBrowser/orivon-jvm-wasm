// The kit's compiler (clang 21.1.2, which has relaxed SIMD on by default) writes the operands of f32x4.relaxed_madd in
// the wrong order: c, a, b for a * b + c, where the instruction takes a, b, c. It does so with -ffp-contract=fast, which
// -ffast-math sets, in vectors written out and in loops it makes vectors of by itself. Without either all is well.
//
//   orivon-cc -O2 -ffp-contract=fast relaxed-madd.c -o m.wasm     here:                    12 16 22 30
//   clang -O2 -ffp-contract=fast relaxed-madd.c -o m              this machine's Linux:    21 32 43 54
//
// The kit 0.1.1 leaves relaxed SIMD out by itself (-mno-relaxed-simd) and prints Linux's line. With the kit 0.1.0: -ffp-contract=off, or that flag.
#include <stdio.h>
typedef float v4 __attribute__((vector_size(16)));
__attribute__((noinline)) v4 f(v4 a, v4 b, v4 c) { return a * b + c; }
int main(void) {
    volatile float x = 2;
    v4 a = {x, 3, 4, 5}, b = {10, 10, 10, 10}, c = {1, 2, 3, 4}, r = f(a, b, c);
    printf("%g %g %g %g\n", r[0], r[1], r[2], r[3]);
}
