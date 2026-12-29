// vm: -Xmx96m -Xmn8m
// timeout: 180
import java.lang.invoke.*;
import java.util.*;
import java.util.concurrent.atomic.*;

// Every way to store a reference, against what a collector has to be told of it. `young`: an old object holds the only reference to a young one, and
// the next young collection has to find it (the card). `hidden`: the only reference is taken out of an old object while the heap is marked, and
// given to a new one (what was there before the store). Each kind is a method of its own, so that a wrong answer names the store that
// lacks its barrier. KindsOfStoresG1 and KindsOfStoresParallel run it with those collectors.
public class KindsOfStores {
    static class Holder { Object plain; volatile Object vol; Object pad; }
    static final class Payload {
        final long id; final long[] body;
        Payload(long id) { this.id = id; body = new long[] {id, ~id, id * 31}; }
        boolean whole(long wanted) { return id == wanted && body.length == 3 && body[0] == id && body[1] == ~id && body[2] == id * 31; }
    }
    interface Store { void put(Holder h, Object[] a, int i, Object v); Object get(Holder h, Object[] a, int i); }

    static final VarHandle PLAIN, VOL, ARRAY = MethodHandles.arrayElementVarHandle(Object[].class);
    static final AtomicReferenceFieldUpdater<Holder, Object> UPDATER = AtomicReferenceFieldUpdater.newUpdater(Holder.class, Object.class, "vol");
    static final MethodHandle SETTER;
    static final java.lang.reflect.Field FIELD;
    static {
        try {
            var l = MethodHandles.lookup();
            PLAIN = l.findVarHandle(Holder.class, "plain", Object.class); VOL = l.findVarHandle(Holder.class, "vol", Object.class);
            SETTER = l.findSetter(Holder.class, "plain", Object.class); FIELD = Holder.class.getDeclaredField("plain");
        } catch (ReflectiveOperationException e) { throw new Error(e); }
    }

    static Store field(java.util.function.BiConsumer<Holder, Object> put) {
        return new Store() {
            public void put(Holder h, Object[] a, int i, Object v) { put.accept(h, v); }
            public Object get(Holder h, Object[] a, int i) { return h.plain; }
        };
    }
    static Store vol(java.util.function.BiConsumer<Holder, Object> put) {
        return new Store() {
            public void put(Holder h, Object[] a, int i, Object v) { put.accept(h, v); }
            public Object get(Holder h, Object[] a, int i) { return h.vol; }
        };
    }
    interface Element { void put(Object[] a, int i, Object v); }
    static Store element(Element put) {
        return new Store() {
            public void put(Holder h, Object[] a, int i, Object v) { put.put(a, i, v); }
            public Object get(Holder h, Object[] a, int i) { return a[i]; }
        };
    }

    static final Map<String, Store> KINDS = new LinkedHashMap<>();
    static {
        KINDS.put("putfield", field((h, v) -> h.plain = v));
        KINDS.put("putfield volatile", vol((h, v) -> h.vol = v));
        KINDS.put("aastore", element((a, i, v) -> a[i] = v));
        KINDS.put("arraycopy", element((a, i, v) -> System.arraycopy(new Object[] {v}, 0, a, i, 1)));
        KINDS.put("arraycopy of itself", element((a, i, v) -> { a[a.length - 1] = v; System.arraycopy(a, a.length - 1, a, i, 1); a[a.length - 1] = null; }));
        KINDS.put("Arrays.fill", element((a, i, v) -> Arrays.fill(a, i, i + 1, v)));
        KINDS.put("VarHandle.set", field((h, v) -> PLAIN.set(h, v)));
        KINDS.put("setOpaque", field((h, v) -> PLAIN.setOpaque(h, v)));
        KINDS.put("setRelease", vol((h, v) -> VOL.setRelease(h, v)));
        KINDS.put("setVolatile", vol((h, v) -> VOL.setVolatile(h, v)));
        KINDS.put("compareAndSet", vol((h, v) -> { if (!VOL.compareAndSet(h, h.vol, v)) throw new Error("lost"); }));
        KINDS.put("weakCompareAndSet", vol((h, v) -> { while (!VOL.weakCompareAndSet(h, h.vol, v)) { } }));
        KINDS.put("compareAndExchange", vol((h, v) -> { Object was = h.vol; if (VOL.compareAndExchange(h, was, v) != was) throw new Error("lost"); }));
        KINDS.put("getAndSet", vol((h, v) -> VOL.getAndSet(h, v)));
        KINDS.put("array compareAndSet", element((a, i, v) -> { if (!ARRAY.compareAndSet(a, i, a[i], v)) throw new Error("lost"); }));
        KINDS.put("array getAndSet", element((a, i, v) -> ARRAY.getAndSet(a, i, v)));
        KINDS.put("updater", vol((h, v) -> UPDATER.set(h, v)));
        KINDS.put("updater getAndSet", vol((h, v) -> UPDATER.getAndSet(h, v)));
        KINDS.put("MethodHandle", field((h, v) -> { try { SETTER.invokeExact(h, v); } catch (Throwable t) { throw new Error(t); } }));
        KINDS.put("reflection", field((h, v) -> { try { FIELD.set(h, v); } catch (IllegalAccessException e) { throw new Error(e); } }));
    }

    static final int N = 3000;
    static Object[] sink = new Object[64];
    static void young(int megabytes) { for (int i = 0; i < megabytes * 256; i++) sink[i & 63] = new byte[4000]; }

    static int youngCase(Store s, Holder[] old, Object[] array) {
        int broken = 0;
        for (int round = 0; round < 6; round++) {
            for (int i = 0; i < N; i++) s.put(old[i], array, i, new Payload(round * 100_000L + i));
            young(10);
            for (int i = 0; i < N; i++) if (!(s.get(old[i], array, i) instanceof Payload p) || !p.whole(round * 100_000L + i)) broken++;
        }
        return broken;
    }

    static volatile boolean end;
    static final AtomicInteger cycles = new AtomicInteger();  // begun and ended collections: odd while there is one
    static final int M = 1500;

    // What is taken out of an old object while the heap is marked stays with a new one until the marking is over: only the store has told of it. The payloads
    // fill whole regions, so that a region nobody was told of is given away.
    static int hiddenCase(Store s, Holder[] old, Object[] array, Random random) {
        int broken = 0;
        for (int round = 0; round < 6; round++) {
            for (int i = 0; i < M; i++) s.put(old[i], array, i, new Large(round * 100_000L + i));
            young(10);
            int now = cycles.get();
            while (cycles.get() == now || (cycles.get() & 1) == 0) Thread.onSpinWait();
            long until = System.nanoTime() + random.nextInt(8_000_000);
            while (System.nanoTime() < until) { }
            for (int i = 0; i < M; i++) {
                Holder fresh = new Holder(); fresh.plain = s.get(old[i], array, i);
                old[i].pad = fresh;
                s.put(old[i], array, i, null);
            }
            now = cycles.get();
            while (cycles.get() == now) Thread.onSpinWait();
            young(12);
            for (int i = 0; i < M; i++) if (!(((Holder) old[i].pad).plain instanceof Large p) || !p.whole(round * 100_000L + i)) broken++;
            for (int i = 0; i < M; i++) old[i].pad = null;
        }
        return broken;
    }
    static final class Large {
        final long id; final long[] body = new long[250];
        Large(long id) { this.id = id; Arrays.fill(body, id); }
        boolean whole(long wanted) { return id == wanted && body.length == 250 && body[0] == id && body[125] == id && body[249] == id; }
    }
    static final class Weight { Weight next; Object other = new int[2]; }

    public static void main(String[] args) throws Exception {
        Holder[] old = new Holder[N];
        for (int i = 0; i < N; i++) old[i] = new Holder();
        Object[] array = new Object[N + 1];
        for (int i = 0; i < 3; i++) System.gc();
        Thread marks = new Thread(() -> { while (!end) { cycles.incrementAndGet(); System.gc(); cycles.incrementAndGet(); try { Thread.sleep(2); } catch (InterruptedException e) { return; } } });
        for (var k : KINDS.entrySet()) System.out.println("young " + k.getKey() + ": broken " + youngCase(k.getValue(), old, array));
        // Enough for the marking to take a while.
        Weight weight = null;
        for (int i = 0; i < 300_000; i++) { Weight w = new Weight(); w.next = weight; weight = w; }
        Random random = new Random(1);
        marks.start();
        for (var k : KINDS.entrySet()) System.out.println("hidden " + k.getKey() + ": broken " + hiddenCase(k.getValue(), old, array, random));
        end = true; marks.join();
        System.out.println(weight.other.getClass().getName());
    }
}
