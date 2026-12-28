public class Monitors {
  static int count; static final Object lock = new Object();
  static synchronized void bump() { count++; }
  public static void main(String[] args) throws Exception {
    Thread[] t = new Thread[8];
    for (int i = 0; i < t.length; i++) { t[i] = new Thread(() -> { for (int k = 0; k < 20000; k++) { bump(); synchronized (lock) { synchronized (lock) { lock.hashCode(); } } } }); t[i].start(); }
    for (Thread x : t) x.join();
    System.out.println(count);
    int[] turn = {0}; StringBuilder order = new StringBuilder();
    Thread[] p = new Thread[3];
    for (int i = 0; i < 3; i++) { int me = i; p[i] = new Thread(() -> { for (int k = 0; k < 5; k++) synchronized (turn) { while (turn[0] % 3 != me) try { turn.wait(); } catch (InterruptedException e) {} order.append(me); turn[0]++; turn.notifyAll(); } }); p[i].start(); }
    for (Thread x : p) x.join();
    System.out.println(order);
    long b = System.nanoTime(); synchronized (lock) { lock.wait(100); }
    System.out.println("timed wait " + ((System.nanoTime() - b) / 1_000_000 >= 90));
    try { lock.notify(); } catch (IllegalMonitorStateException e) { System.out.println("not owner"); }
    System.out.println(Thread.holdsLock(lock));
  }
}
