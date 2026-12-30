// Threads that wait for each other are found, and named with what they hold and want.
import java.lang.management.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;

public class Deadlock {
  static void both(Object a, Object b, CyclicBarrier at) throws Exception { synchronized (a) { at.await(); synchronized (b) { System.out.println("never"); } } }
  static void locks(ReentrantLock a, ReentrantLock b, CyclicBarrier at) throws Exception { a.lock(); at.await(); b.lock(); System.out.println("never"); }
  interface Body { void run() throws Exception; }
  static Thread start(String name, Body b) { Thread t = new Thread(() -> { try { b.run(); } catch (Exception e) { System.out.println(name + " " + e); } }, name); t.setDaemon(true); t.start(); return t; }
  static String names(ThreadMXBean bean, long[] ids) { if (ids == null) return "none"; TreeSet<String> s = new TreeSet<>(); for (ThreadInfo i : bean.getThreadInfo(ids, true, true)) s.add(i.getThreadName() + " " + i.getThreadState() + " for one of " + i.getLockOwnerName() + " holds " + i.getLockedMonitors().length + "+" + i.getLockedSynchronizers().length); return s.toString(); }
  static void until(Thread t, Thread.State s) throws Exception { for (int i = 0; i < 2000 && t.getState() != s; i++) Thread.sleep(5); }
  /** Until it waits for a lock, not only for the others at the barrier. */
  static void untilLock(Thread t) throws Exception { for (int i = 0; i < 2000 && !(LockSupport.getBlocker(t) instanceof AbstractOwnableSynchronizer); i++) Thread.sleep(5); until(t, Thread.State.WAITING); }
  /** Until it waits for this very monitor: a thread is also blocked for a moment while a class is loaded. */
  static void untilFor(ThreadMXBean bean, Thread t, Object o) throws Exception {
    for (int i = 0; i < 2000; i++, Thread.sleep(5)) { ThreadInfo of = bean.getThreadInfo(t.getId()); if (of != null && t.getState() == Thread.State.BLOCKED && of.getLockInfo() != null && of.getLockInfo().getIdentityHashCode() == System.identityHashCode(o)) return; }
  }
  public static void main(String[] args) throws Exception {
    ThreadMXBean bean = ManagementFactory.getThreadMXBean();
    System.out.println(bean.isObjectMonitorUsageSupported() + " " + bean.isSynchronizerUsageSupported() + " " + names(bean, bean.findDeadlockedThreads()) + " " + names(bean, bean.findMonitorDeadlockedThreads()));
    Object a = new Object(), b = new Object(), c = new Object(); CyclicBarrier at = new CyclicBarrier(3);
    Thread[] t = { start("one", () -> both(a, b, at)), start("two", () -> both(b, c, at)), start("three", () -> both(c, a, at)) };
    Object[] next = {b, c, a};
    for (int i = 0; i < 3; i++) untilFor(bean, t[i], next[i]);
    System.out.println(names(bean, bean.findDeadlockedThreads())); System.out.println(names(bean, bean.findMonitorDeadlockedThreads()));
    ReentrantLock l = new ReentrantLock(), m = new ReentrantLock(); CyclicBarrier two = new CyclicBarrier(2);
    Thread[] u = { start("four", () -> locks(l, m, two)), start("five", () -> locks(m, l, two)) };
    for (Thread x : u) untilLock(x);
    System.out.println(names(bean, bean.findDeadlockedThreads())); System.out.println(names(bean, bean.findMonitorDeadlockedThreads()));
    StackTraceElement[] s = t[0].getStackTrace(); System.out.println(s[0] + " " + s.length);
  }
}
