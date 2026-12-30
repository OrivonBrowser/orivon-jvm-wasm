import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Hold <threads> <seconds> <calls deep> [step]: that many threads that live at once, each having used that much of its stack, then a wait;
 * a line after every <step> of them. Ends with what stopped it, and starts one thread more once all have ended.
 */
public class Hold {
    static long down(int n, long v) { long a = v * 31 + n; return n == 0 ? a : down(n - 1, a) ^ a; }

    public static void main(String[] a) throws Exception {
        int want = Integer.parseInt(a[0]), seconds = Integer.parseInt(a[1]), deep = Integer.parseInt(a[2]), step = a.length > 3 ? Integer.parseInt(a[3]) : 50;
        CountDownLatch go = new CountDownLatch(1);
        Thread[] all = new Thread[want];
        java.util.concurrent.atomic.LongAdder up = new java.util.concurrent.atomic.LongAdder(), right = new java.util.concurrent.atomic.LongAdder(), over = new java.util.concurrent.atomic.LongAdder();
        int begun = 0; Throwable stopped = null;
        long t0 = System.nanoTime();
        while (begun < want) {
            long own = begun;
            Thread t = new Thread(() -> {
                long v;
                try { v = down(deep, own); } catch (StackOverflowError e) { over.increment(); return; } finally { up.increment(); }
                try { go.await(); } catch (InterruptedException e) { return; }
                if (v == down(deep, own)) right.increment();
            });
            try { t.start(); } catch (Throwable e) { stopped = e; break; }
            all[begun++] = t;
            if (begun % step == 0) {
                while (up.sum() < begun) Thread.sleep(5);
                System.out.println("up " + begun + " after " + (System.nanoTime() - t0) / 1000000 + " ms");
                if (seconds > 0) Thread.sleep(700);
            }
        }
        while (up.sum() < begun) Thread.sleep(5);
        System.out.println("held " + begun + " " + stopped);
        TimeUnit.SECONDS.sleep(seconds);
        go.countDown();
        for (int i = 0; i < begun; i++) all[i].join();
        Thread last = new Thread(() -> System.out.println("one more"));
        last.start(); last.join();
        System.out.println("right " + right.sum() + " of " + begun + ", stack ended in " + over.sum());
    }
}
