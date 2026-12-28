import java.math.*;
import java.util.*;

public class Numbers {
  public static void main(String[] args) {
    System.out.println(Integer.MIN_VALUE / -1); System.out.println(Long.MIN_VALUE / -1); System.out.println(Integer.MIN_VALUE % -1);
    System.out.println((int) Float.NaN + " " + (int) 1e30 + " " + (long) -1e30 + " " + (char) -1.5 + 0);
    System.out.println(-7 / 2 + " " + -7 % 2 + " " + Math.floorDiv(-7, 2) + " " + Math.floorMod(-7, 2) + " " + (-16 >>> 28) + " " + (1 << 33) + " " + (1L << 65));
    double h = 0; float fh = 0; long mix = 17;
    for (int i = 1; i < 200000; i++) { h += Math.sin(i) / i + Math.sqrt(i) * 1e-6; fh += 1f / i; mix = mix * 6364136223846793005L + 1442695040888963407L; mix ^= mix >>> 29; }
    System.out.println(Double.toHexString(h) + " " + Float.toHexString(fh) + " " + mix);
    System.out.println(StrictMath.pow(2, 0.5) + " " + Math.exp(10) + " " + Math.log(10) + " " + Math.cbrt(27) + " " + Math.atan2(1, 1) + " " + Math.fma(0.1, 10, -1));
    System.out.println(Math.round(-2.5) + " " + Math.rint(2.5) + " " + -0.0 + " " + Math.min(-0.0, 0.0) + " " + (0.0 == -0.0) + " " + Double.compare(0.0, -0.0));
    BigInteger f = BigInteger.ONE; for (int i = 2; i <= 100; i++) f = f.multiply(BigInteger.valueOf(i)); System.out.println(f);
    System.out.println(new BigDecimal("1").divide(new BigDecimal("7"), 40, RoundingMode.HALF_EVEN));
    try { Math.multiplyExact(1 << 20, 1 << 20); } catch (ArithmeticException e) { System.out.println(e.getMessage()); }
    Random r = new Random(1234); System.out.println(r.nextInt() + " " + r.nextDouble() + " " + r.nextGaussian());
    int[] a = r.ints(100000, -1000, 1000).toArray(); Arrays.parallelSort(a); System.out.println(a[0] + " " + a[50000] + " " + a[99999] + " " + Arrays.hashCode(a));
    System.out.println(Long.numberOfTrailingZeros(64) + " " + Integer.bitCount(-1) + " " + Integer.reverseBytes(0x01020304) + " " + Long.divideUnsigned(-1L, 3));
  }
}
