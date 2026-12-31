// needs: quiet
// timeout: 120
// vm: -Xmx128m -XX:+UnlockDiagnosticVMOptions -XX:-UseObjectMonitorTable -XX:AsyncDeflationInterval=0 -XX:GuaranteedAsyncDeflationInterval=0
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Threads begin while four others make the virtual machine ask for memory of its own, a monitor at a time, in a program that has little left: all it
 * may have is taken but one piece, the 16 MB and 64 KB for each living thread that a start asks for (os::create_thread), and some more. That piece
 * has to be there for those others too while a thread is made: else the virtual machine ends. It is a matter of a millisecond, so it is tried in
 * many rounds. What was taken is given back at the end of each, and a start that found no room goes on.
 * No table of the monitors (the first option): it grows by megabytes in one piece, which are not there with nothing wrong. No monitor is given back
 * while a round lasts (the others): a thread does that when it gets to it, late on a busy machine, and what a round takes would be a matter of luck.
 * So it is 200 bytes for each, 10 MB in all, of the 16 MB and more that there are.
 * A computer has more than a test may take, so on desktop Java nothing is taken.
 */
public class StartWhileFull {
    static final int MB = 1 << 20;
    static final boolean PAGE = System.getProperty("os.arch").startsWith("wasm");
    static sun.misc.Unsafe memory;

    /** All that can be had but one piece of `left` bytes. */
    static List<Long> take(long left) {
        List<Long> taken = new ArrayList<>();
        long hole = memory.allocateMemory(left);
        for (int size = 256 * MB; size >= MB / 4; size /= 2) {
            try { for (;;) taken.add(memory.allocateMemory(size)); } catch (OutOfMemoryError e) { }
        }
        memory.freeMemory(hole);
        return taken;
    }

    /** `n` objects somebody waited for: each has a monitor, which is not the heap's. Who is interrupted does not wait. */
    static Object[] waitedFor(int n) {
        Object[] all = new Object[n];
        for (int i = 0; i < n; i++) {
            Object o = all[i] = new Object();
            synchronized (o) {
                Thread.currentThread().interrupt();
                try { o.wait(1); throw new AssertionError("not interrupted"); } catch (InterruptedException e) { }
            }
        }
        return all;
    }

    public static void main(String[] args) throws Exception {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        memory = (sun.misc.Unsafe) field.get(null);
        int rounds = Integer.getInteger("rounds", 60), each = Integer.getInteger("each", 12_000), more = Integer.getInteger("more", 2048);
        AtomicInteger ran = new AtomicInteger(), monitors = new AtomicInteger();
        ExecutorService makers = Executors.newFixedThreadPool(4);
        int begun = 0;
        for (int round = 0; round <= rounds; round++) {
            // The first round makes what every later one finds made.
            List<Long> taken = PAGE && round > 0 ? take(16L * MB + 64 * 1024 * (Thread.activeCount() + 12) + more * 1024L) : List.of();
            AtomicInteger busy = new AtomicInteger(4);
            List<Future<Object[]>> made = new ArrayList<>();
            for (int i = 0; i < 4; i++) made.add(makers.submit(() -> {
                try { return waitedFor(each); }
                finally { Thread.interrupted(); if (busy.decrementAndGet() == 0) for (long block : taken) memory.freeMemory(block); }
            }));
            while (busy.get() > 0) {
                Thread[] few = new Thread[3];
                for (int i = 0; i < few.length; i++) { few[i] = new Thread(ran::incrementAndGet); few[i].start(); begun++; }
                for (Thread t : few) t.join();
            }
            for (var m : made) monitors.addAndGet(m.get().length);
        }
        makers.shutdown();
        System.err.println(begun + " begun");
        System.out.println("all that began ran: " + (ran.get() == begun) + ", monitors " + monitors);
        System.out.println("Java stands: " + (waitedFor(10).length == 10));
    }
}
