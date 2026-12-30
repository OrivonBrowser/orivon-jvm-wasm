// vm: -Xmx96m
import java.lang.ref.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

// Four threads change a graph of old and young objects while it is marked, copied and compacted; then every object is still whole and every
// reference still leads to the object it was given. MovingGraphG1 and MovingGraphParallel run it with those collectors.
public class MovingGraph {
    static final class Node {
        final int id; final long check; final byte[] body; volatile Node next; Node other; Object[] many;
        Node(int id, int size) { this.id = id; check = id * 0x9E3779B97F4A7C15L; body = new byte[size]; Arrays.fill(body, (byte) id); }
        boolean whole() { return check == id * 0x9E3779B97F4A7C15L && (body.length == 0 || body[0] == (byte) id && body[body.length - 1] == (byte) id); }
    }

    static final int THREADS = 4, PLACES = 6000;
    static final AtomicReferenceArray<Node> shared = new AtomicReferenceArray<>(PLACES);
    static final AtomicInteger broken = new AtomicInteger();

    static long mutate(int thread, int rounds) {
        Random random = new Random(thread);
        Node[] own = new Node[PLACES / 2];  // old after a few collections, and written all the time
        List<WeakReference<Node>> weak = new ArrayList<>();
        long check = 0;
        for (int i = 0; i < rounds; i++) {
            Node n = new Node(random.nextInt(1 << 20), random.nextInt(64));
            check = check * 31 + n.id;
            int at = random.nextInt(own.length);
            Node old = own[at];
            if (old != null) {
                if (!old.whole()) broken.incrementAndGet();
                n.next = old.next; n.other = own[random.nextInt(own.length)];
                if (n.other != null && !n.other.whole()) broken.incrementAndGet();
                // A list never grows without end.
                if (i % 7 == 0) n.next = null;
                old.next = null; old.other = n;
            }
            if (i % 50 == 0) { n.many = new Object[100 + random.nextInt(400)]; for (int k = 0; k < n.many.length; k += 3) n.many[k] = own[random.nextInt(own.length)]; }
            if (i % 9 == 0 && old != null && old.many != null) System.arraycopy(old.many, 0, old.many, 1, old.many.length - 1);
            own[at] = n;
            Node was = shared.getAndSet(random.nextInt(PLACES), i % 3 == 0 ? null : n);
            if (was != null && !was.whole()) broken.incrementAndGet();
            if (i % 200 == 0) weak.add(new WeakReference<>(n));
            // Cut what hangs on what, or all of it stays alive.
            if (i % 11 == 0) { Node x = own[random.nextInt(own.length)]; if (x != null) { x.other = null; x.many = null; } }
            if (i % 5000 == 0) { byte[] large = new byte[600_000 + thread]; large[large.length - 1] = 1; check += large[large.length - 1] + large[0]; }
        }
        for (Node n : own) for (Node x = n; x != null; x = x.next) { if (!x.whole()) broken.incrementAndGet(); check += x.id; }
        for (WeakReference<Node> w : weak) { Node x = w.get(); if (x != null && !x.whole()) broken.incrementAndGet(); }
        return check;
    }

    public static void main(String[] args) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        List<Future<Long>> parts = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) { int thread = t; parts.add(pool.submit(() -> mutate(thread, 60_000))); }
        for (int i = 0; i < 4; i++) { System.gc(); Thread.sleep(50); }
        for (Future<Long> part : parts) System.out.println(part.get());
        pool.shutdown();
        System.gc();
        for (int i = 0; i < PLACES; i++) { Node n = shared.get(i); if (n != null && !n.whole()) broken.incrementAndGet(); }
        System.out.println("broken " + broken);
    }
}
