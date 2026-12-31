// needs: quiet
// timeout: 120
import java.lang.reflect.Proxy;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Threads are begun until no more can be, 480 at most. Java stands afterwards: the refusal is an OutOfMemoryError, those that began go on, and the virtual machine still has memory of its own. */
public class FullOfThreads {
    static long down(int n, long v) { long a = v * 31 + n; return n == 0 ? a : down(n - 1, a) ^ a; }

    /** Classes made, compiled loops and garbage: each asks the virtual machine for memory that is not the heap's. */
    static int work(int n) throws Exception {
        int right = 0;
        for (int i = 0; i < n; i++) {
            int own = i;
            ClassLoader loader = new ClassLoader(FullOfThreads.class.getClassLoader()) { };
            Callable<?> made = (Callable<?>) Proxy.newProxyInstance(loader, new Class<?>[] {Callable.class}, (p, m, a) -> own);
            if ((Integer) made.call() == own) right++;
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 20_000; i++) { text.append(i % 10); if (text.length() > 5000) text.setLength(0); }
        System.gc();
        return right;
    }

    public static void main(String[] args) throws Exception {
        int most = args.length > 0 ? Integer.parseInt(args[0]) : 480;
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger wrong = new AtomicInteger(), ended = new AtomicInteger();
        Thread[] all = new Thread[most];
        int begun = 0;
        String refusal = "OutOfMemoryError";
        try {
            for (; begun < most; begun++) {
                long own = begun;
                all[begun] = new Thread(() -> {
                    long v = down(300, own);
                    try { go.await(); } catch (InterruptedException e) { wrong.incrementAndGet(); }
                    if (v != down(300, own)) wrong.incrementAndGet();
                    ended.incrementAndGet();
                });
                all[begun].start();
            }
        } catch (Throwable t) { refusal = t.getClass().getSimpleName(); }
        System.err.println(begun + " begun");
        System.out.println("refused by " + refusal);
        System.out.println("while they wait: " + work(50));
        go.countDown();
        for (int i = 0; i < begun; i++) all[i].join();
        System.out.println("all that began have ended: " + (ended.get() == begun) + ", wrong " + wrong.get());
        Thread more = new Thread(() -> System.out.println("another begins"));
        more.start(); more.join();
        System.out.println("afterwards: " + work(50));
    }
}
