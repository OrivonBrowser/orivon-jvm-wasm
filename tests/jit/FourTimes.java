// timeout: 120
// A method that gets to its branches one after the other, and one that was hot while its class was being initialised.
public class FourTimes {
  static class K0 { static int c; static int f(int x) { return c += x; } }
  static class K1 { static int c; static int f(int x) { return c += x; } }
  static class K2 { static int c; static int f(int x) { return c += x; } }
  static class K3 { static int c; static int f(int x) { return c += x; } }
  static class K4 { static int c; static int f(int x) { return c += x; } }
  static class K5 { static int c; static int f(int x) { return c += x; } }
  static int phases(int kind, int x) {
    int r = 0;
    switch (kind) { case 0: r = K0.f(x); break; case 1: r = K1.f(x); break; case 2: r = K2.f(x); break; case 3: r = K3.f(x); break; case 4: r = K4.f(x); break; case 5: r = K5.f(x); break; }
    for (int i = 0; i < 40; i++) r = r * 31 + i;
    return r;
  }
  static class Early {
    static int[] table = new int[256];
    static int put(int i) { int r = table[i & 255]; for (int k = 0; k < 40; k++) r = r * 31 + k; return table[i & 255] = r; }
    static { for (int i = 0; i < 1000; i++) put(i); }
  }
  static class Late {
    static int[] table = new int[256];
    static int put(int i) { int r = table[i & 255]; for (int k = 0; k < 40; k++) r = r * 31 + k; return table[i & 255] = r; }
  }
  static long sink;
  interface Body { int run(int i); }
  static long time(Body b) { long best = Long.MAX_VALUE; for (int q = 0; q < 15; q++) { long t = System.nanoTime(); for (int i = 0; i < 100_000; i++) sink += b.run(i); best = Math.min(best, System.nanoTime() - t); } return best / 100_000; }
  public static void main(String[] a) {
    long[] t = new long[6];
    for (int kind = 0; kind < 6; kind++) { int k = kind; t[k] = time(i -> phases(k, i)); System.err.println("branch " + k + ": " + t[k] + " ns a call"); }
    long before = Math.min(t[1], Math.min(t[2], t[3]));
    System.out.println("the fifth branch is " + (t[4] > 2 * before + 40 ? "far slower" : "as fast") + ", the sixth " + (t[5] > 2 * before + 40 ? "far slower" : "as fast"));
    long early = time(Early::put), late = time(Late::put);
    System.err.println("hot in <clinit>: " + early + " ns, not there: " + late + " ns a call");
    System.out.println("hot in <clinit> is " + (early > 2 * late + 40 ? "far slower" : "as fast"));
  }
}
