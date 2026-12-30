// release: 21
import java.lang.management.*;
import java.util.*;
import java.util.concurrent.locks.*;

// What one thread is told of another one's calls and locks: a whole stack, not its first frame.
public class StackOfAnother {
    static final Object first = new Object(), second = new Object();
    static final ReentrantLock own = new ReentrantLock();
    static volatile boolean end;

    static void outer(int n) { if (n > 0) outer(n - 1); else synchronized (first) { middle(); } }
    static void middle() { own.lock(); try { synchronized (second) { inner(); } } finally { own.unlock(); } }
    static void inner() { synchronized (StackOfAnother.class) { while (!end) try { StackOfAnother.class.wait(); } catch (InterruptedException e) { return; } } }

    static void show(String what, StackTraceElement[] stack) {
        StringBuilder text = new StringBuilder(what + " " + stack.length + ":");
        for (StackTraceElement e : stack) if (e.getClassName().startsWith("StackOfAnother")) text.append(' ').append(e.getMethodName().replaceAll("lambda.*", "lambda")).append(e.getLineNumber());
        System.out.println(text);
    }

    public static void main(String[] args) throws Exception {
        for (int i = 0; i < 2000; i++) outerWarm(i % 9);  // compiled, so that such frames are there too
        Thread t = new Thread(() -> outer(5), "asked");
        t.start();
        while (t.getState() != Thread.State.WAITING) Thread.sleep(1);
        show("getStackTrace", t.getStackTrace());
        show("getAllStackTraces", Thread.getAllStackTraces().get(t));
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        show("getThreadInfo", threads.getThreadInfo(t.threadId(), 100).getStackTrace());
        show("getThreadInfo 3", threads.getThreadInfo(t.threadId(), 3).getStackTrace());
        for (ThreadInfo info : threads.dumpAllThreads(true, true)) {
            if (!info.getThreadName().equals("asked")) continue;
            show("dumpAllThreads", info.getStackTrace());
            for (MonitorInfo m : info.getLockedMonitors()) System.out.println("monitor " + m.getClassName() + " at depth " + m.getLockedStackDepth() + " in " + m.getLockedStackFrame().getMethodName());
            for (LockInfo l : info.getLockedSynchronizers()) System.out.println("synchronizer " + l.getClassName());
        }
        synchronized (StackOfAnother.class) { end = true; StackOfAnother.class.notifyAll(); }
        t.join();

        // Two threads that wait for each other are found.
        Object a = new Object(), b = new Object(); var both = new java.util.concurrent.CyclicBarrier(2);
        for (int i = 0; i < 2; i++) {
            Object mine = i == 0 ? a : b, other = i == 0 ? b : a;
            Thread d = new Thread(() -> { synchronized (mine) { try { both.await(); } catch (Exception e) { } synchronized (other) { System.out.println("never"); } } }, "dead" + i);
            d.setDaemon(true); d.start();
        }
        long[] dead = null; for (int i = 0; i < 500 && dead == null; i++) { Thread.sleep(10); dead = threads.findDeadlockedThreads(); }
        System.out.println("deadlocked " + (dead == null ? 0 : dead.length));
    }

    static int outerWarm(int n) { return n == 0 ? 0 : 1 + outerWarm(n - 1); }
}
