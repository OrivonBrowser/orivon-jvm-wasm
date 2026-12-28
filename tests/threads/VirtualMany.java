// release: 21
// timeout: 180
import java.util.*;
import java.util.concurrent.*;

// 200 virtual threads at once, and 5,000 short ones one after another.
public class VirtualMany {
  public static void main(String[] args) throws Exception {
    CountDownLatch up = new CountDownLatch(200), go = new CountDownLatch(1);
    var all = new ArrayList<Thread>();
    for (int i = 0; i < 200; i++) all.add(Thread.startVirtualThread(() -> { up.countDown(); try { go.await(); } catch (InterruptedException e) {} }));
    System.out.println("200 up " + up.await(120, TimeUnit.SECONDS)); go.countDown(); for (var t : all) t.join(); System.out.println("200 joined");
    int[] n = {0};
    for (int i = 0; i < 5000; i++) { Thread t = Thread.startVirtualThread(() -> n[0]++); t.join(); }
    System.out.println("in a row " + n[0]);
  }
}
