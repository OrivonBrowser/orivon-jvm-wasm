// release: 27
// timeout: 120
// A shared arena is closed by one thread while others run a loop whose accesses are copied into it: each of them stops with the exception, and nothing is written once close() has returned.
import java.lang.foreign.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

public class ClosedUnder {
  static long fill(MemorySegment s) { long i = 0; while (true) { s.setAtIndex(JAVA_LONG, i & 63, i); i++; } }
  public static void main(String[] a) throws Exception {
    int stopped = 0; var after = new AtomicInteger();
    for (int round = 0; round < 60; round++) {
      Arena arena = Arena.ofShared(); MemorySegment s = arena.allocate(JAVA_LONG, 64);
      var begun = new CountDownLatch(2); Thread[] t = new Thread[2]; var how = new ConcurrentLinkedQueue<String>();
      for (int k = 0; k < 2; k++) { t[k] = new Thread(() -> { begun.countDown(); try { fill(s); } catch (IllegalStateException e) { how.add("closed"); } catch (Throwable e) { how.add(e.toString()); } try { s.get(JAVA_LONG, 0); after.incrementAndGet(); } catch (IllegalStateException e) { } }); t[k].start(); }
      begun.await(); Thread.sleep(round % 20);
      while (true) try { arena.close(); break; } catch (IllegalStateException e) { Thread.onSpinWait(); }
      for (Thread x : t) x.join();
      for (String h : how) if (h.equals("closed")) stopped++; else System.out.println(h);
    }
    System.out.println("stopped " + stopped + ", read after it " + after);
  }
}
