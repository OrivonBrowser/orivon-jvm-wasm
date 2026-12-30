// timeout: 120
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** 480 threads that live at once, each with some of its own stack used and a value of its own: java.mdx promises 512, Java's own included. */
public class HoldThreads {
    static final int THREADS = 480;

    static long down(int n, long v) { long a = v * 31 + n; return n == 0 ? a : down(n - 1, a) ^ a; }

    public static void main(String[] args) throws Exception {
        CountDownLatch there = new CountDownLatch(THREADS), go = new CountDownLatch(1);
        LongAdder sum = new LongAdder();
        AtomicReference<Throwable> wrong = new AtomicReference<>();
        Thread[] all = new Thread[THREADS];
        int begun = 0;
        try {
            for (int i = 0; i < THREADS; i++) {
                long own = i;
                all[i] = new Thread(() -> {
                    long v = down(300, own);
                    there.countDown();
                    try { go.await(); } catch (InterruptedException e) { wrong.set(e); }
                    if (v != down(300, own)) wrong.set(new IllegalStateException("thread " + own));
                    sum.add(v);
                });
                all[i].start();
                begun++;
            }
        } catch (Throwable t) { wrong.set(t); }
        System.out.println(begun + " begun");
        boolean stood = there.await(90, TimeUnit.SECONDS);
        System.out.println(stood ? "all at once" : there.getCount() + " missing");
        go.countDown();
        for (int i = 0; i < begun; i++) all[i].join();
        System.out.println(sum.sum() + " " + wrong.get());
    }
}
