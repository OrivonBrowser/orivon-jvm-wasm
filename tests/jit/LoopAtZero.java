// timeout: 120
// The same loop twice: at the first bytecode of its method, and after another statement.
public class LoopAtZero {
  static int i, n; static long sum;
  static void atZero() { while (i < n) { sum += i * 31 ^ sum; i++; } }
  static void later() { int z = 0; while (i < n) { sum += i * 31 ^ sum; i++; } }
  public static void main(String[] a) {
    final int big = 20_000_000;
    for (int k = 0; k < 4; k++) {
      i = 0; n = big; long t = System.nanoTime(); later(); long one = System.nanoTime() - t;
      i = 0; n = big; t = System.nanoTime(); atZero(); long two = System.nanoTime() - t;
      System.err.println("round " + k + ": later " + one / (big / 1000) + " ps, at zero " + two / (big / 1000) + " ps a time round");
      System.out.println("round " + k + ", at zero is " + (two > 8 * one ? "far slower" : "as fast"));
      // From here on both are compiled methods.
      for (int j = 0; j < 30000; j++) { i = 0; n = 3; atZero(); i = 0; later(); }
    }
  }
}
