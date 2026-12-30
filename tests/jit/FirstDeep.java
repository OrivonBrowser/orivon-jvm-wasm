// The first deep recursion of a method with a loop in it: the loop is compiled while the method is not, and calls the method from there. Each of these is that for one more
// method: 2,500 calls, where desktop Java does 4,000 to 8,000 with 1 MB of stack.
public class FirstDeep {
  static final int N = 2500;
  static int largest(int[] a, int from) { if (from == a.length) return 0; int s = 0; for (int i = from; i < a.length; i++) s += a[i]; return Math.max(s, largest(a, from + 1)); }
  /** The call is in the loop. */
  static int within(int n, int[] seen) { int s = 0; for (int i = 0; i < 4; i++) { seen[i]++; if (i == 2 && n > 0) s += within(n - 1, seen); } return s + 1; }
  static long wide(int n, long a, long b, long c) { long d = a ^ b, e = b ^ c, s = 0; for (int i = 0; i < 20; i++) s += d * i ^ e; return n == 0 ? s : s ^ wide(n - 1, b, c, s); }
  synchronized int locked(int n) { int s = 0; for (int i = 0; i < 20; i++) s += i; synchronized (FirstDeep.class) { return n == 0 ? s : s + locked(n - 1); } }
  /** Its loop is its first statement. */
  static int first(int n, int k) { while (k > 0) { k--; if (k == 1 && n > 0) return 1 + first(n - 1, 5); } return 0; }
  static int caught(int n) { int s = 0; for (int i = 0; i < 20; i++) s += i; if (n == 0) throw new IllegalStateException("at the bottom"); try { return caught(n - 1); } finally { bottom += s; } }
  static int bottom;
  static class Early { static final int VALUE; static int down(int n) { int s = 0; for (int i = 0; i < 20; i++) s += i; return n == 0 ? s : s + down(n - 1); } static { VALUE = down(N); } }
  interface Run { Object run(); }
  static void now(String what, Run r) { String s; try { s = "" + r.run(); } catch (StackOverflowError e) { s = "StackOverflowError"; } catch (IllegalStateException e) { s = e.getMessage(); } System.out.println(what + ": " + s); }
  public static void main(String[] x) throws Exception {
    int[] a = new int[N]; java.util.Arrays.fill(a, 3);
    now("largest", () -> largest(a, 0)); now("within", () -> within(N, new int[4])); now("wide", () -> wide(N, 1, 2, 3)); now("locked", () -> new FirstDeep().locked(N)); now("first", () -> first(N, 5));
    now("caught", () -> caught(N)); System.out.println(bottom); now("in a class's initialiser", () -> Early.VALUE);
    Thread t = new Thread(() -> now("largest, in another thread", () -> largest(a, 0))); t.start(); t.join();
  }
}
