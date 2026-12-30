import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** What time does in a program whose tab nobody looks at: how late sleeps, fixed rates, pings and answers are. One line each `every` seconds. */
public class Back {
    static final class Late {
        final List<Long> all = new ArrayList<>();
        synchronized void add(long us) { all.add(us); }
        synchronized String take() {
            if (all.isEmpty()) return "none";
            Collections.sort(all); int n = all.size();
            String s = n + "x p50 " + ms(all.get(n / 2)) + " p99 " + ms(all.get(n * 99 / 100)) + " max " + ms(all.get(n - 1));
            all.clear(); return s;
        }
        static String ms(long us) { return String.format(Locale.ROOT, "%.1f", us / 1000.0); }
    }
    static final Late sleep1 = new Late(), sleep100 = new Late(), rate = new Late(), timed = new Late(), ping = new Late();
    static final AtomicLong answered = new AtomicLong(), drawn = new AtomicLong();
    static volatile long work;

    /** seconds, every, port to serve on, port to ping */
    public static void main(String[] args) throws Exception {
        int seconds = Integer.parseInt(args[0]), every = Integer.parseInt(args[1]), serve = Integer.parseInt(args[2]), dial = Integer.parseInt(args[3]);
        sleeper(1, sleep1); sleeper(100, sleep100);
        ScheduledExecutorService pool = Executors.newScheduledThreadPool(2, r -> { Thread t = new Thread(r); t.setDaemon(true); return t; });
        long[] due = { System.nanoTime() + 50_000_000 };
        pool.scheduleAtFixedRate(() -> { rate.add(Math.max(0, System.nanoTime() - due[0]) / 1000); due[0] += 50_000_000; }, 50, 50, TimeUnit.MILLISECONDS);
        Object lock = new Object();
        daemon(() -> { while (true) { long t = System.nanoTime(); synchronized (lock) { lock.wait(250); } timed.add((System.nanoTime() - t) / 1000 - 250_000); } });
        if (serve > 0) daemon(() -> { try (ServerSocket s = new ServerSocket()) { s.bind(new InetSocketAddress("127.0.0.1", serve)); System.out.println("listening"); while (true) { Socket c = s.accept(); daemon(() -> { try (c) { var in = new BufferedReader(new InputStreamReader(c.getInputStream())); var out = c.getOutputStream(); for (String l; (l = in.readLine()) != null; ) { out.write((l + "\n").getBytes()); answered.incrementAndGet(); } } }); } } });
        if (dial > 0) daemon(() -> { try (Socket s = new Socket("127.0.0.1", dial)) { s.setTcpNoDelay(true); var in = new BufferedReader(new InputStreamReader(s.getInputStream())); var out = s.getOutputStream(); for (int i = 0; ; i++) { long t = System.nanoTime(); out.write(("ping " + i + "\n").getBytes()); in.readLine(); ping.add((System.nanoTime() - t) / 1000); Thread.sleep(200); } } });
        daemon(() -> { while (true) { long x = 0; for (int i = 0; i < 5_000_000; i++) x = x * 31 + i; if (x == 1) System.out.println(x); work++; Thread.sleep(50); } });
        long began = System.nanoTime(), wall = System.currentTimeMillis(), lastWork = 0;
        for (int i = 1; i * every <= seconds; i++) {
            Thread.sleep(Math.max(1, began / 1_000_000 + 1000L * i * every - System.nanoTime() / 1_000_000));
            long w = work;
            System.out.printf(Locale.ROOT, "%d s | sleep1 %s | sleep100 %s | rate50 %s | wait250 %s | ping %s | answered %d | drawn %d | work %d | wall-nano %d ms%n",
                (System.nanoTime() - began) / 1_000_000_000, sleep1.take(), sleep100.take(), rate.take(), timed.take(), ping.take(), answered.getAndSet(0), drawn.getAndSet(0), w - lastWork,
                (System.currentTimeMillis() - wall) - (System.nanoTime() - began) / 1_000_000);
            lastWork = w;
        }
        System.exit(0);
    }
    static void sleeper(int ms, Late to) { daemon(() -> { while (true) { long t = System.nanoTime(); Thread.sleep(ms); to.add((System.nanoTime() - t) / 1000 - ms * 1000L); } }); }
    static void daemon(Life.Action a) { Life.daemon(a); }
}
