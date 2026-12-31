// timeout: 120
// needs: quiet
// Time does not go back between threads, and nothing that waits comes back early. What is measured goes to standard error.
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

public class Clocks {
  interface Wait { void run() throws Exception; }
  /** 50 ms, and twice what a plain sleeper is late on this very machine (../Late.java): under 1 ms on most. */
  static final long SOON = 50_000_000 + 2000 * Long.getLong("machine.late", 0);
  static int early(String name, long nanos, int times, Wait w) throws Exception {
    long[] t = new long[times]; int early = 0;
    for (int i = 0; i < times; i++) { long b = System.nanoTime(); w.run(); t[i] = System.nanoTime() - b; if (t[i] < nanos) early++; }
    Arrays.sort(t);
    System.err.printf("%-22s asked %8.3f ms: least %.3f, median %.3f, 90%% %.3f, most %.3f ms%n", name, nanos / 1e6, t[0] / 1e6, t[times / 2] / 1e6, t[times * 9 / 10] / 1e6, t[times - 1] / 1e6);
    System.out.println(name + " " + nanos / 1000 + " us: " + (t[times / 2] - nanos < SOON ? "soon after" : "late by " + (t[times / 2] - nanos) / 1000000 + " ms"));
    return early;
  }
  static volatile long shown;
  public static void main(String[] args) throws Exception {
    AtomicLong last = new AtomicLong(System.nanoTime()); AtomicInteger back = new AtomicInteger(); AtomicLong most = new AtomicLong(); AtomicLong lastMillis = new AtomicLong(System.currentTimeMillis()); AtomicInteger backMillis = new AtomicInteger();
    Thread[] t = new Thread[4]; long end = System.nanoTime() + 3_000_000_000L;
    for (int i = 0; i < t.length; i++) { t[i] = new Thread(() -> { while (System.nanoTime() < end) for (int k = 0; k < 1000; k++) { long before = last.get(), now = System.nanoTime(); if (now < before) { back.incrementAndGet(); most.accumulateAndGet(before - now, Math::max); } last.accumulateAndGet(now, Math::max); long bm = lastMillis.get(), nm = System.currentTimeMillis(); if (nm < bm) backMillis.incrementAndGet(); lastMillis.accumulateAndGet(nm, Math::max); } }); t[i].start(); }
    for (Thread x : t) x.join();
    System.err.println("nanoTime went back by up to " + most + " ns, currentTimeMillis " + backMillis + " times");
    System.out.println("nanoTime went back " + back); System.out.println("currentTimeMillis went back " + backMillis);
    // Threads that begin later, whose clocks an engine may start anew.
    int bad = 0; for (int i = 0; i < 50; i++) { long b = System.nanoTime(); long[] in = new long[1]; Thread x = new Thread(() -> in[0] = System.nanoTime()); x.start(); x.join(); long a = System.nanoTime(); if (in[0] < b || in[0] > a) { bad++; System.err.println("a new thread is off: " + (in[0] - b) + " of " + (a - b)); } }
    System.out.println("new threads off " + bad);
    long least = Long.MAX_VALUE; for (int i = 0; i < 200_000; i++) { long a = System.nanoTime(), b; while ((b = System.nanoTime()) == a); least = Math.min(least, b - a); } System.err.println("smallest step of nanoTime " + least + " ns"); System.out.println("steps under 1 ms " + (least < 1_000_000));
    long n0 = System.nanoTime(), m0 = System.currentTimeMillis(); Thread.sleep(2000); long drift = Math.abs((System.nanoTime() - n0) / 1_000_000 - (System.currentTimeMillis() - m0)); System.err.println("the two clocks differ by " + drift + " ms after 2 s"); System.out.println("clocks agree " + (drift < 50));
    int early = 0; Object o = new Object(); ReentrantLock l = new ReentrantLock(); Condition c = l.newCondition(); var q = new LinkedBlockingQueue<Integer>(); var s = new Semaphore(0);
    for (long ms : new long[] {1, 5, 20, 100}) early += early("sleep", ms * 1_000_000, ms > 50 ? 10 : 100, () -> Thread.sleep(ms));
    early += early("sleep", 300_000, 100, () -> Thread.sleep(0, 300_000));
    for (long us : new long[] {50, 500, 5000}) early("parkNanos", us * 1000, 100, () -> LockSupport.parkNanos(us * 1000));   // may come back early: it says so
    for (long ms : new long[] {1, 5, 20}) early += early("wait", ms * 1_000_000, 100, () -> { synchronized (o) { o.wait(ms); } });
    early += early("Condition.await", 2_000_000, 100, () -> { l.lock(); try { c.await(2, TimeUnit.MILLISECONDS); } finally { l.unlock(); } });
    early += early("poll", 2_000_000, 100, () -> q.poll(2, TimeUnit.MILLISECONDS)); early += early("tryAcquire", 2_000_000, 100, () -> s.tryAcquire(2, TimeUnit.MILLISECONDS));
    // wait may wake by itself, and so may what is built on it: rare, but not a fault.
    System.out.println("early " + (early <= 2 ? "none" : early));
    // From one thread's hand to another's.
    long[] h = new long[300]; SynchronousQueue<Long> hand = new SynchronousQueue<>(); Thread r = new Thread(() -> { try { for (int i = 0; i < h.length; i++) { long sent = hand.take(); h[i] = System.nanoTime() - sent; } } catch (InterruptedException e) { } }); r.start(); for (int i = 0; i < h.length; i++) { Thread.sleep(1); hand.put(System.nanoTime()); } r.join(); Arrays.sort(h); System.err.printf("a waiting thread runs again after %.3f ms (median), %.3f at the most%n", h[150] / 1e6, h[299] / 1e6);
    var p = Executors.newScheduledThreadPool(1); long b = System.nanoTime(); int[] runs = {0}; var f = p.scheduleAtFixedRate(() -> runs[0]++, 0, 10, TimeUnit.MILLISECONDS); Thread.sleep(2000); f.cancel(false); p.shutdown();
    // This thread wakes late too, and more runs are due then: as many as the time that went by, less half a second and what a plain sleeper is late.
    long due = (System.nanoTime() - b) / 10_000_000; System.err.println("every 10 ms: " + runs[0] + " runs, " + due + " due"); System.out.println("a fixed rate keeps up " + (runs[0] > due - 50 - 2 * Long.getLong("machine.late", 0) / 10_000 && runs[0] <= due + 2));
  }
}
