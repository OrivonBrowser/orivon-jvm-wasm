// release: 21
// timeout: 120
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;
import java.util.stream.*;

public class VirtualThreads {
  public static void main(String[] args) throws Exception {
    try (var es = Executors.newVirtualThreadPerTaskExecutor()) {
      var fs = IntStream.range(0, 2000).mapToObj(i -> es.submit(() -> { Thread.sleep(20); return i; })).toList();
      long sum = 0; for (var f : fs) sum += f.get(); System.out.println(sum);
    }
    Thread v = Thread.ofVirtual().name("v1").start(() -> System.out.println(Thread.currentThread().isVirtual() + " " + Thread.currentThread().getName())); v.join();
    var q = new SynchronousQueue<Integer>(); Thread p = Thread.startVirtualThread(() -> { try { for (int i = 0; i < 1000; i++) q.put(i); } catch (InterruptedException e) {} });
    int total = 0; for (int i = 0; i < 1000; i++) total += q.take(); p.join(); System.out.println(total);
    Object lock = new Object(); int[] c = {0}; ReentrantLock l = new ReentrantLock();
    var all = IntStream.range(0, 200).mapToObj(i -> Thread.startVirtualThread(() -> { synchronized (lock) { try { lock.wait(5); } catch (InterruptedException e) {} c[0]++; } l.lock(); l.unlock(); })).toList();
    for (var x : all) x.join(); System.out.println(c[0]);
    Thread s = Thread.startVirtualThread(() -> { try { Thread.sleep(60000); } catch (InterruptedException e) { System.out.println("virtual interrupted"); } }); Thread.sleep(50); s.interrupt(); s.join();
    ThreadLocal<String> tl = new ThreadLocal<>(); tl.set("m"); Thread.startVirtualThread(() -> System.out.println(tl.get())).join();
  }
}
