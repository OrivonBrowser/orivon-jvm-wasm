import java.util.concurrent.*;
import java.util.concurrent.locks.*;

public class Interrupts {
  interface Blocking { void run() throws Exception; }
  static void interrupted(String what, Blocking b) throws Exception {
    String[] got = {"returned"};
    Thread t = new Thread(() -> { try { b.run(); } catch (InterruptedException e) { got[0] = "InterruptedException flag=" + Thread.currentThread().isInterrupted(); } catch (Exception e) { got[0] = e.getClass().getSimpleName(); } });
    t.start(); Thread.sleep(60); t.interrupt(); t.join(20000); System.out.println(what + ": " + got[0]);
  }
  public static void main(String[] args) throws Exception {
    interrupted("sleep", () -> Thread.sleep(60000));
    Object o = new Object(); interrupted("wait", () -> { synchronized (o) { o.wait(); } });
    interrupted("queue", () -> new LinkedBlockingQueue<>().take());
    interrupted("latch", () -> new CountDownLatch(1).await());
    ReentrantLock l = new ReentrantLock(); l.lock(); interrupted("lockInterruptibly", l::lockInterruptibly);
    Thread self = new Thread(() -> {}); self.start(); interrupted("join", () -> Thread.currentThread().join());
    interrupted("park", () -> { LockSupport.park(); System.out.println("  unparked, flag=" + Thread.interrupted()); });
    Thread.currentThread().interrupt(); try { Thread.sleep(1); } catch (InterruptedException e) { System.out.println("pending interrupt thrown"); }
    self.join(); System.out.println(self.getState());
  }
}
