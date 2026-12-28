import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

public class Locks {
  public static void main(String[] args) throws Exception {
    ReentrantLock l = new ReentrantLock(true); Condition c = l.newCondition();
    AtomicInteger n = new AtomicInteger(); LongAdder add = new LongAdder(); int[] plain = {0};
    Thread[] t = new Thread[6];
    for (int i = 0; i < t.length; i++) { t[i] = new Thread(() -> { for (int k = 0; k < 3000; k++) { l.lock(); try { plain[0]++; } finally { l.unlock(); } n.incrementAndGet(); add.increment(); } }); t[i].start(); }
    for (Thread x : t) x.join();
    System.out.println(plain[0] + " " + n + " " + add.sum());
    ReadWriteLock rw = new ReentrantReadWriteLock(); rw.readLock().lock();
    Thread w = new Thread(() -> { try { System.out.println("writer got it " + rw.writeLock().tryLock(50, TimeUnit.MILLISECONDS)); } catch (InterruptedException e) {} }); w.start(); w.join(); rw.readLock().unlock();
    StampedLock s = new StampedLock(); long stamp = s.tryOptimisticRead(); System.out.println(s.validate(stamp)); s.unlockWrite(s.writeLock()); System.out.println(s.validate(stamp));
    Semaphore sem = new Semaphore(2); System.out.println(sem.tryAcquire(2) + " " + sem.tryAcquire()); sem.release(2);
    CountDownLatch go = new CountDownLatch(1), done = new CountDownLatch(4); CyclicBarrier bar = new CyclicBarrier(4, () -> System.out.println("barrier tripped"));
    for (int i = 0; i < 4; i++) new Thread(() -> { try { go.await(); bar.await(); } catch (Exception e) {} done.countDown(); }).start();
    go.countDown(); System.out.println(done.await(20, TimeUnit.SECONDS));
    l.lock(); long b = System.nanoTime(); System.out.println(c.await(60, TimeUnit.MILLISECONDS) + " " + ((System.nanoTime() - b) >= 50_000_000L)); l.unlock();
    Exchanger<String> ex = new Exchanger<>(); Thread e = new Thread(() -> { try { System.out.println("thread got " + ex.exchange("B")); } catch (InterruptedException q) {} }); e.start(); String got = ex.exchange("A"); e.join(); System.out.println("main got " + got);
    Phaser ph = new Phaser(1); ph.register(); new Thread(ph::arriveAndDeregister).start(); ph.arriveAndAwaitAdvance(); System.out.println(ph.getPhase());
  }
}
