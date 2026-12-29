// release: 21
// What a thread is doing, asked for in each of the four ways there are: every way tells all its frames, and the locks each frame holds.
import java.lang.management.*;
import java.util.*;
import java.util.concurrent.locks.*;

public class AllTraces {
  static volatile boolean stop; static volatile long sink; static final Object lock = new Object();
  static void work(int k) throws Exception { Object o = new Object(); switch (k) { case 0 -> { while (!stop) sink++; } case 1 -> Thread.sleep(60_000); case 2 -> { synchronized (o) { o.wait(); } } case 3 -> LockSupport.park(); default -> { synchronized (lock) { sink++; } } } }
  static void holds(int k) throws Exception { Object o = new StringBuilder(); synchronized (o) { work(k); } }
  static void top(int k) throws Exception { holds(k); }
  static String s(StackTraceElement[] s) { StringBuilder b = new StringBuilder(); for (var f : s) if (f.getClassName().equals("AllTraces") && !f.getMethodName().startsWith("lambda")) b.append(f.getMethodName()).append(':').append(f.getLineNumber()).append(' '); return b.toString(); }
  static String locked(ThreadInfo i) { StringBuilder b = new StringBuilder(); for (MonitorInfo m : i.getLockedMonitors()) b.append(m.getClassName().replaceAll(".*\\.", "")).append(" in ").append(m.getLockedStackFrame().getMethodName()).append(' '); return b.toString(); }
  public static void main(String[] a) throws Exception {
    ThreadMXBean m = ManagementFactory.getThreadMXBean(); String[] names = {"runs", "sleeps", "waits", "parks", "blocked"};
    for (int k = 0; k < 5; k++) { int kk = k; stop = false; Thread t = new Thread(() -> { try { top(kk); } catch (Exception e) { } }, names[k]);
      synchronized (lock) { t.start(); Thread.State want = new Thread.State[] {Thread.State.RUNNABLE, Thread.State.TIMED_WAITING, Thread.State.WAITING, Thread.State.WAITING, Thread.State.BLOCKED}[k];
        for (int i = 0; i < 2000 && (t.getState() != want || !s(t.getStackTrace()).startsWith("work")); i++) Thread.sleep(5);
        System.out.println(names[k] + " getStackTrace " + s(t.getStackTrace())); System.out.println(names[k] + " getAllStackTraces " + s(Thread.getAllStackTraces().get(t)));
        ThreadInfo one = m.getThreadInfo(new long[] {t.threadId()}, true, true)[0]; System.out.println(names[k] + " getThreadInfo " + s(one.getStackTrace()) + "holds " + locked(one));
        for (ThreadInfo i : m.dumpAllThreads(true, true)) if (i.getThreadName().equals(names[k])) System.out.println(names[k] + " dumpAllThreads " + s(i.getStackTrace()) + "holds " + locked(i)); }
      stop = true; t.interrupt(); t.join(); }
    System.out.println("this one " + s(Thread.getAllStackTraces().get(Thread.currentThread())));
  }
}
