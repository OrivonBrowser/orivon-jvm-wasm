// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:-UseWasmJIT
// Interpreted, the stack may end where a lock is taken: the locks this method already has have to be given back.
public class OverflowInLocks {
  static Object[] a = new Object[100000], b = new Object[100000], c = new Object[100000];
  static int depth;
  static void down(int n) { depth = n; synchronized (a[n]) { synchronized (b[n]) { synchronized (c[n]) { down(n + 1); } } } }
  static void from(int k) { if (k == 0) down(0); else from(k - 1); }
  public static void main(String[] x) {
    for (int i = 0; i < a.length; i++) { a[i] = new Object(); b[i] = new Object(); c[i] = new Object(); }
    int ends = 0, held = 0;
    for (int r = 0; r < 300; r++) {
      try { from(r % 60); } catch (StackOverflowError e) { ends++; }
      boolean left = false;
      for (int i = Math.max(0, depth - 2); i <= depth + 1; i++) if (Thread.holdsLock(a[i]) | Thread.holdsLock(b[i]) | Thread.holdsLock(c[i])) { left = true; a[i] = new Object(); b[i] = new Object(); c[i] = new Object(); }
      if (left) held++;
    }
    System.out.println("overflows " + ends + ", locks left " + held);
  }
}
