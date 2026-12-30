// timeout: 120
// As many calls as programs count on with the megabyte of stack each thread has on a desktop: 4,000 of a small method, and what a recursion through a lambda, a lock,
// reflection and a regular expression takes there. Then an overflow for each, after which everything goes on.
import java.util.function.*;

public class Deep {
  static int plain(int n) { return n == 0 ? 0 : 1 + plain(n - 1); }
  synchronized long locked(int n, long a, double b) { return n == 0 ? a : 1 + locked(n - 1, a + 1, b * 2); }
  static int caught(int n) { try { return n == 0 ? 0 : 1 + caught(n - 1); } finally { count++; } }
  static int count;
  static IntUnaryOperator[] f = new IntUnaryOperator[1];
  static int reflected(int n) throws ReflectiveOperationException { return n == 0 ? 0 : 1 + (Integer) Deep.class.getDeclaredMethod("reflected", int.class).invoke(null, n - 1); }
  static int endlesslyReflected(int n) throws ReflectiveOperationException { return n < 0 ? 0 : 1 + (Integer) Deep.class.getDeclaredMethod("endlesslyReflected", int.class).invoke(null, n + 1); }
  /** The end is found at the bottom of a call that Java's own methods make. */
  static Object many(int n) { Object[] o = { n }; for (int i = 0; i < 2000; i++) o = new Object[] { o }; return java.util.Arrays.deepHashCode(o); }
  static int endless(int n) { return n < 0 ? 0 : 1 + endless(n + 1); }
  synchronized int endlessLocked(int n) { return n < 0 ? 0 : 1 + endlessLocked(n + 1); }
  static void all() {
    try {
      f[0] = n -> n == 0 ? 0 : 1 + f[0].applyAsInt(n - 1);
      for (int i = 0; i < 40; i++) {
        String s = plain(4000) + " " + new Deep().locked(3500, 1, 1) + " " + caught(4000) + " " + f[0].applyAsInt(2500) + " " + reflected(500) + " " + "ab".repeat(500).matches("(a|b)*");
        if (i == 0 || i == 39) System.out.println(s);
        int overflows = 0; Deep d = new Deep();
        try { endless(1); } catch (StackOverflowError e) { overflows++; }
        try { d.endlessLocked(1); } catch (StackOverflowError e) { overflows++; }
        try { f[0].applyAsInt(-1); } catch (StackOverflowError e) { overflows++; }
        if (i % 8 == 0) try { endlesslyReflected(1); } catch (StackOverflowError e) { overflows++; } catch (java.lang.reflect.InvocationTargetException e) { Throwable t = e; while (t.getCause() != null) t = t.getCause(); if (t instanceof StackOverflowError) overflows++; } else overflows++;
        if (many(i).equals(0) || overflows != 4 || Thread.holdsLock(d)) System.out.println("round " + i + ": " + overflows + " overflows, locked: " + Thread.holdsLock(d));
      }
    } catch (ReflectiveOperationException e) { e.printStackTrace(); }
  }
  public static void main(String[] args) throws Exception {
    all();
    Thread t = new Thread(Deep::all); t.start(); t.join();
    Thread large = new Thread(null, () -> System.out.println("asked for 64 MB: " + plain(200000)), "large", 64 << 20); large.start(); large.join();
  }
}
