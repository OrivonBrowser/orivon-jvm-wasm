// release: 17
// What management and a thread dump say of another thread: all its frames, and the locks it holds in each.
import java.lang.management.*;
import java.util.*;

public class OtherThreads {
    static final Object outer = new StringBuilder("outer"), inner = new StringBuilder("inner");

    static void hold() {
        synchronized (outer) {
            middle();
        }
    }

    static void middle() {
        synchronized (inner) {
            sleep();
        }
    }

    static void sleep() {
        try {
            Thread.sleep(60_000);
        } catch (InterruptedException e) {
            System.out.println("woken");
        }
    }

    static void show(String how, ThreadInfo info) {
        System.out.println(how);
        for (StackTraceElement e : info.getStackTrace()) {
            if (e.getClassName().equals("OtherThreads")) System.out.println("  " + e);
        }
        for (MonitorInfo m : info.getLockedMonitors()) System.out.println("  holds a " + m.getClassName() + " since " + m.getLockedStackFrame());
    }

    public static void main(String[] args) throws Exception {
        Thread t = new Thread(OtherThreads::hold, "holder");
        t.start();
        while (t.getState() != Thread.State.TIMED_WAITING) Thread.sleep(5);
        ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        long[] id = {t.getId()};
        show("getThreadInfo with a depth", bean.getThreadInfo(id, 100)[0]);
        show("getThreadInfo with locks", bean.getThreadInfo(id, true, true)[0]);
        for (ThreadInfo i : bean.dumpAllThreads(true, false)) if (i.getThreadName().equals("holder")) show("dumpAllThreads", i);
        System.out.println("getStackTrace");
        for (StackTraceElement e : t.getStackTrace()) if (e.getClassName().equals("OtherThreads")) System.out.println("  " + e);
        t.interrupt();
        t.join();
    }
}
