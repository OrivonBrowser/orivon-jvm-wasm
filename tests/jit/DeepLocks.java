// release: 27
// A synchronized block needs a little more of the thread's memory, and nothing of the engine's stack: 3,000 calls deep there is room for it, whatever depth they begin at.
public class DeepLocks {
  final Object lock = new Object(), other = new Object();
  int one(int n) { synchronized (lock) { return n == 0 ? 0 : 1 + one(n - 1); } }
  int two(int n, long a, long b) { long c = a ^ b; synchronized (lock) { synchronized (other) { return n == 0 ? (int) (c & 0) : 1 + two(n - 1, b, c); } } }
  /** The block is entered on the way back, at every depth. */
  int back(int n) { int r = n == 0 ? 0 : 1 + back(n - 1); synchronized (lock) { return r; } }
  int plain(int n) { return n == 0 ? 0 : 1 + plain(n - 1); }
  static int from(int k, java.util.function.IntSupplier r) { return k > 0 ? from(k - 1, r) : r.getAsInt(); }
  static void count(String what, int depth, java.util.function.IntSupplier r) {
    int failed = 0;
    for (int k = 0; k < 100; k++) try { if (from(k, r) != depth) System.out.println("wrong"); } catch (StackOverflowError e) { failed++; }
    System.out.println(what + ": " + failed + " of 100 ended in a StackOverflowError");
  }
  public static void main(String[] a) throws Exception {
    DeepLocks s = new DeepLocks();
    for (int i = 0; i < 300; i++) { s.one(5); s.two(5, 1, 2); s.back(5); s.plain(5); }
    count("without a monitor", 3000, () -> s.plain(3000)); count("in a synchronized block", 3000, () -> s.one(3000));
    count("in two of them", 1500, () -> s.two(1500, 3, 4)); count("on the way back", 3000, () -> s.back(3000));
    // Where it does end, no monitor is left behind.
    for (int k = 0; k < 40; k++) try { from(k, () -> s.two(1 << 30, 3, 4)); } catch (StackOverflowError e) { }
    System.out.println("held: " + Thread.holdsLock(s.lock) + " " + Thread.holdsLock(s.other));
    Thread t = new Thread(() -> { synchronized (s.lock) { synchronized (s.other) { System.out.println("free for others"); } } }); t.setDaemon(true); t.start(); t.join(20000);
  }
}
