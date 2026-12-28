// timeout: 120
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class ManyThreads {
  public static void main(String[] args) throws Exception {
    AtomicInteger n = new AtomicInteger(); CountDownLatch up = new CountDownLatch(200), go = new CountDownLatch(1);
    Thread[] t = new Thread[200];
    for (int i = 0; i < 200; i++) { t[i] = new Thread(() -> { up.countDown(); try { go.await(); } catch (InterruptedException e) {} Object o = new Object(); synchronized (o) { n.incrementAndGet(); } }); t[i].start(); }
    System.out.println(up.await(60, TimeUnit.SECONDS)); go.countDown(); for (Thread x : t) x.join(); System.out.println(n);
    for (int i = 0; i < 500; i++) { Thread s = new Thread(n::incrementAndGet); s.start(); s.join(); }
    System.out.println(n);
  }
}
