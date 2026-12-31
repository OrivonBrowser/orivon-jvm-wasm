/* fma and fmaf of the C library round twice in two cases.
 * Linux prints: -0 / 1.50000012 / -0
 * The kit's 0.1.1 prints: 0 / 1.50000024 / 0: a product too small for a double loses its sign when zero is added, and
 * where the sum lies half way between two floats, what the double lost of it does not count.
 * The kit 0.3.0 prints Linux's line.
 *   cc -fno-builtin fma.c -o f -lm && ./f */
#include <math.h>
#include <stdio.h>
int main(void) {
  volatile double tiny = 0x1p-1000, zero = 0; volatile float a = 0x1.000002p0f, b = 0x1.8p0f, c = -0x1p-75f;
  printf("%g / %.9g / %g\n", fma(tiny, -tiny, zero), fmaf(a, b, c), fma(-0x1p-1022, 0x1p-54, zero));
  return 0;
}
