// A recursion that takes a lock at each level, 2,000 deep on the main thread: far from any limit, so it always gets to its end.
public class DeepLocks {
  final Object lock = new Object();
  int block(int n) { synchronized (lock) { return n == 0 ? 0 : 1 + block(n - 1); } }
  synchronized int method(int n) { return n == 0 ? 0 : 1 + method(n - 1); }
  int two(int n) { synchronized (this) { synchronized (lock) { return n == 0 ? 0 : 1 + two(n - 1); } } }
  int run(int which, int levels, int n) { return levels > 0 ? run(which, levels - 1, n) : which == 0 ? block(n) : which == 1 ? method(n) : two(n); }
  public static void main(String[] a) {
    DeepLocks s = new DeepLocks();
    for (int which = 0; which < 3; which++) {
      int bad = 0;
      for (int i = 0; i < 2000; i++) try { if (s.run(which, i % 100, 2000) != 2000) bad++; } catch (StackOverflowError e) { bad++; }
      System.out.println("overflows " + bad + " held " + Thread.holdsLock(s.lock) + Thread.holdsLock(s));
    }
  }
}
