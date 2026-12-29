import java.io.*;
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.lang.management.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static java.lang.constant.ConstantDescs.*;

/** One command each for a limit of the engine, the host or the site. What is printed is what desktop Java prints too, but for lines that begin with "~". */
public class Limits {
    public static void main(String[] a) throws Throwable {
        switch (a[0]) {
            case "methods" -> methods(num(a, 1), num(a, 2), num(a, 3));
            case "threadmethods" -> threadMethods(num(a, 1), num(a, 2));
            case "storm" -> storm(num(a, 1), num(a, 2));
            case "threads" -> threads(num(a, 1));
            case "churn" -> churn(num(a, 1));
            case "loaders" -> loaders(num(a, 1), num(a, 2));
            case "heap" -> heap(num(a, 1));
            case "direct" -> direct(num(a, 1));
            case "meta" -> meta(num(a, 1));
            case "many" -> many(Path.of(a[1]), num(a, 2));
            case "large" -> large(Path.of(a[1]), num(a, 2));
            case "fill" -> fill(Path.of(a[1]), num(a, 2));
            case "bigmethod" -> bigMethod(num(a, 1));
            case "max" -> { long m = Runtime.getRuntime().maxMemory() >> 20; System.out.println("max " + m); byte[][] hold = new byte[(int) m][]; int n = 0; try { for (; n < m; n++) { hold[n] = new byte[1 << 20]; hold[n][5] = (byte) n; } } catch (OutOfMemoryError e) { int k = n; hold = null; System.out.println("~held " + k + " MB, " + e.getMessage()); } }
            default -> { System.err.println("no such command: " + a[0]); System.exit(64); }
        }
    }
    static int num(String[] a, int i) { return Integer.parseInt(a[i]); }
    static long ms(long from) { return (System.nanoTime() - from) / 1_000_000; }
    static void aside(String s) { System.out.println("~" + s); System.out.flush(); }

    static final MethodTypeDesc III = MethodTypeDesc.of(CD_int, CD_int, CD_int);

    /** A class of `n` methods m0.. of (int, int) -> int, each other arithmetic than the next, so that no two compile to the same code. */
    static byte[] classOf(String name, int n, int seed) {
        return ClassFile.of().build(ClassDesc.of(name), c -> {
            c.withFlags(ClassFile.ACC_PUBLIC);
            for (int i = 0; i < n; i++) {
                int k = seed * 100_003 + i;
                c.withMethodBody("m" + i, III, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, b -> {
                    b.iload(0).loadConstant(k | 1).imul().iload(1).ixor();
                    if (k % 3 == 0) b.loadConstant(k % 31).ishl().iload(0).iadd();
                    if (k % 5 == 0) b.i2l().loadConstant((long) k * 7919L).ladd().l2i();
                    if (k % 7 == 0) b.i2d().loadConstant(1.5).dmul().d2i();
                    b.ireturn();
                });
            }
            // Calls each `times` times and adds up what they answer.
            c.withMethodBody("all", III, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, b -> {
                b.iconst_0().istore(2).iconst_0().istore(3);
                Label top = b.newLabel(), end = b.newLabel();
                b.labelBinding(top).iload(3).iload(1).if_icmpge(end);
                for (int i = 0; i < n; i++) b.iload(2).iload(3).iload(0).invokestatic(ClassDesc.of(name), "m" + i, III).iadd().istore(2);
                b.iinc(3, 1).goto_(top).labelBinding(end).iload(2).ireturn();
            });
        });
    }
    static int expected(int n, int seed, int x, int times) {
        int sum = 0;
        for (int j = 0; j < times; j++) for (int i = 0; i < n; i++) sum += one(seed * 100_003 + i, j, x);
        return sum;
    }
    static int one(int k, int a, int b) { int v = (a * (k | 1)) ^ b; if (k % 3 == 0) v = (v << (k % 31)) + a; if (k % 5 == 0) v = (int) ((long) v + (long) k * 7919L); if (k % 7 == 0) v = (int) (v * 1.5); return v; }

    static final class Own extends ClassLoader { Own() { super(Limits.class.getClassLoader()); } Class<?> of(String name, byte[] b) { return defineClass(name, b, 0, b.length); } }
    static MethodHandle all(Class<?> c) throws Throwable { return MethodHandles.publicLookup().findStatic(c, "all", MethodType.methodType(int.class, int.class, int.class)); }

    /** `total` methods in classes of `each`, called `times` times: far more compiled methods than the table has places. */
    static void methods(int total, int each, int times) throws Throwable {
        long began = System.nanoTime(); int wrong = 0, classes = total / each; Own own = new Own(); MethodHandle[] h = new MethodHandle[classes];
        long part = began;
        for (int c = 0; c < classes; c++) {
            h[c] = all(own.of("G" + c, classOf("G" + c, each, c)));
            if ((int) h[c].invokeExact(77, times) != expected(each, c, 77, times)) wrong++;
            if (c % (classes / 10) == classes / 10 - 1) { aside((c + 1) * each + " methods, last tenth " + ms(part) + " ms"); part = System.nanoTime(); }
        }
        System.out.println("first round wrong " + wrong);
        for (int round = 0; round < 3; round++) { long t = System.nanoTime(); for (int c = 0; c < classes; c++) if ((int) h[c].invokeExact(5 + round, 60) != expected(each, c, 5 + round, 60)) wrong++; aside("again " + ms(t) + " ms"); }
        System.out.println("wrong " + wrong);
        // A program that goes on is still as fast as before.
        long t = System.nanoTime(); long s = 0; for (int i = 0; i < 5; i++) s += Life.work(5); aside("known work " + ms(t) + " ms"); System.out.println("sum " + s);
    }

    /** Threads that live at once and each run all of the same `methods` compiled methods. */
    static void threadMethods(int threads, int methods) throws Throwable {
        int each = 100, classes = methods / each; Own own = new Own(); MethodHandle[] h = new MethodHandle[classes]; int[] want = new int[classes];
        for (int c = 0; c < classes; c++) { h[c] = all(own.of("G" + c, classOf("G" + c, each, c))); want[c] = expected(each, c, 9, 300); if ((int) h[c].invokeExact(9, 300) != want[c]) System.out.println("wrong alone " + c); }
        aside("all compiled"); AtomicInteger wrong = new AtomicInteger(), done = new AtomicInteger(); CountDownLatch end = new CountDownLatch(threads), hold = new CountDownLatch(1);
        List<Thread> all = new ArrayList<>(); long began = System.nanoTime(); int started = 0; int[] w2 = new int[classes]; for (int c = 0; c < classes; c++) w2[c] = expected(each, c, 9, 220);
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> { try { for (int c = 0; c < classes; c++) if ((int) h[c].invokeExact(9, 220) != w2[c]) wrong.incrementAndGet(); done.incrementAndGet(); } catch (Throwable e) { System.out.println("thread: " + e); } end.countDown(); try { hold.await(); } catch (InterruptedException e) { } });
            try { t.start(); started++; } catch (OutOfMemoryError e) { System.out.println("start " + i + ": " + e.getMessage()); break; }
        }
        for (int last = -1; !end.await(10, TimeUnit.SECONDS) && done.get() < started; ) { if (done.get() != last) aside("done " + (last = done.get()) + " after " + ms(began)); }
        aside("took " + ms(began) + " ms"); System.out.println("started " + started + ", done " + done + ", wrong " + wrong); hold.countDown();
    }

    /** Eight threads that each meet other new methods at once, as a large program does at its start. */
    static void storm(int threads, int methodsEach) throws Throwable {
        AtomicInteger wrong = new AtomicInteger(); Thread[] all = new Thread[threads]; long began = System.nanoTime();
        for (int i = 0; i < threads; i++) { int k = i; (all[i] = new Thread(() -> { try { Own own = new Own(); for (int c = 0; c < methodsEach / 50; c++) { int seed = k * 1000 + c; if ((int) all(own.of("S" + seed, classOf("S" + seed, 50, seed))).invokeExact(3, 250) != expected(50, seed, 3, 250)) wrong.incrementAndGet(); } } catch (Throwable e) { System.out.println(e); wrong.incrementAndGet(); } })).start(); }
        for (Thread t : all) t.join();
        aside("took " + ms(began) + " ms"); System.out.println("wrong " + wrong);
    }

    /** As many as there may be, one too many, and all again once they are gone. */
    static void threads(int most) throws Throwable {
        for (int round = 0; round < 2; round++) {
            CountDownLatch hold = new CountDownLatch(1); List<Thread> all = new ArrayList<>(); String end = "none refused"; long began = System.nanoTime();
            for (int i = 0; i < most; i++) { Thread t = new Thread(() -> { try { hold.await(); } catch (InterruptedException e) { } }); try { t.start(); all.add(t); } catch (OutOfMemoryError e) { end = e.getMessage(); break; } }
            aside("round " + round + ": " + all.size() + " in " + ms(began) + " ms, then: " + end);
            // The program works on with every thread there: files, compiling, collecting.
            Path p = Files.createTempFile("t", ""); Files.writeString(p, "x"); Files.delete(p); long s = Life.work(20); System.gc();
            hold.countDown(); for (Thread t : all) t.join(); System.out.println("round " + round + " over, sum " + s);
        }
    }

    static void churn(int count) throws Throwable {
        long began = System.nanoTime(), part = began; AtomicInteger ran = new AtomicInteger();
        for (int i = 0; i < count; i++) { Thread t = new Thread(ran::incrementAndGet); t.start(); t.join(); if (i % (count / 10) == count / 10 - 1) { aside((i + 1) + " threads, last tenth " + ms(part) + " ms"); part = System.nanoTime(); } }
        System.out.println("ran " + ran);
    }

    /** Loaders made and dropped, each with a class whose methods get hot. */
    static void loaders(int count, int methods) throws Throwable {
        long part = System.nanoTime(); int wrong = 0; ClassLoadingMXBean b = ManagementFactory.getClassLoadingMXBean();
        for (int i = 0; i < count; i++) { if ((int) all(new Own().of("L", classOf("L", methods, i))).invokeExact(3, 300) != expected(methods, i, 3, 300)) wrong++; if (i % (count / 10) == count / 10 - 1) { long w = System.nanoTime(); Life.work(5); aside((i + 1) + " loaders, last tenth " + ms(part) + " ms, known work " + ms(w) + " ms, unloaded " + b.getUnloadedClassCount()); part = System.nanoTime(); } }
        for (int i = 0; i < 5; i++) { System.gc(); Thread.sleep(50); }
        // Code that is new to the program: still compiled?
        long t = System.nanoTime(); long s = 0; for (int i = 0; i < 3000; i++) s += ((java.util.Map<?, ?>) new Fresh("{\"a\":[1,2,3,{\"b\":\"text with some length\"}],\"c\":12345,\"d\":{\"e\":[7,8,9]}}").value()).size(); aside("fresh code " + ms(t) + " ms"); System.out.println("sum " + s);
        System.out.println("wrong " + wrong + ", unloaded most " + (b.getUnloadedClassCount() > count * 9 / 10));
    }

    static void heap(int times) {
        int caught = 0; long part = System.nanoTime(), s = 0;
        for (int i = 0; i < times; i++) {
            List<Object> hold = new ArrayList<>();
            try { while (true) hold.add(switch (i % 4) { case 0 -> new byte[1 << 20]; case 1 -> new int[10]; case 2 -> new String("x" + i); default -> new Object[1000]; }); }
            catch (OutOfMemoryError e) { hold = null; caught++; if (!e.getMessage().equals("Java heap space") && !e.getMessage().startsWith("GC overhead")) System.out.println(e.getMessage()); }
            s += Life.work(1);
            if (i % (times / 5) == times / 5 - 1) { aside((i + 1) + " times, last part " + ms(part) + " ms"); part = System.nanoTime(); }
        }
        System.out.println("caught " + caught + ", sum " + s);
    }

    static void direct(int times) throws Throwable {
        int caught = 0;
        for (int i = 0; i < times; i++) { List<ByteBuffer> hold = new ArrayList<>(); try { while (true) { ByteBuffer b = ByteBuffer.allocateDirect(8 << 20); b.put(4095, (byte) 1); hold.add(b); } } catch (OutOfMemoryError e) { if (i == 0) aside(hold.size() * 8 + " MB, " + e.getMessage()); hold = null; caught++; } }
        System.out.println("caught " + caught);
    }

    static void meta(int classes) throws Throwable {
        List<Object> hold = new ArrayList<>(); int n = 0;
        try { for (; n < classes; n++) hold.add(new Own().of("M" + n, classOf("M" + n, 50, n))); System.out.println("all made"); } catch (OutOfMemoryError e) { int k = n; hold = null; System.out.println(e.getMessage()); aside("after " + k); }
        System.out.println("sum " + Life.work(3));
    }

    static void many(Path dir, int count) throws Throwable {
        Files.createDirectories(dir); long part = System.nanoTime();
        for (int i = 0; i < count; i++) { if (i % 1000 == 0) Files.createDirectories(dir.resolve("d" + i / 1000)); Files.writeString(dir.resolve("d" + i / 1000).resolve("f" + i), "file " + i); if (i % (count / 10) == count / 10 - 1) { aside((i + 1) + " files, last tenth " + ms(part) + " ms"); part = System.nanoTime(); } }
        long t = System.nanoTime(); try (var s = Files.walk(dir)) { System.out.println("found " + s.filter(Files::isRegularFile).count()); } aside("walk " + ms(t) + " ms");
        t = System.nanoTime(); int wrong = 0; Random r = new Random(1); for (int i = 0; i < 2000; i++) { int k = r.nextInt(count); if (!Files.readString(dir.resolve("d" + k / 1000).resolve("f" + k)).equals("file " + k)) wrong++; } System.out.println("wrong " + wrong); aside("2000 reads " + ms(t) + " ms");
        t = System.nanoTime(); try (var s = Files.walk(dir)) { for (Path p : (Iterable<Path>) s.sorted(Comparator.reverseOrder())::iterator) Files.delete(p); } System.out.println("left " + Files.exists(dir)); aside("deleted in " + ms(t) + " ms");
    }

    /** A sparse walk over a file larger than 4 GB: a block written at each `step`, places on both sides of 2 and 4 GB, all read back. */
    static void large(Path file, int megabytes) throws Throwable {
        long size = (long) megabytes << 20, began = System.nanoTime();
        try (FileChannel f = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            ByteBuffer block = ByteBuffer.allocateDirect(4 << 20);
            for (long at = 0; at < size; at += 4 << 20) { block.clear(); while (block.hasRemaining()) block.putLong(at + block.position()); block.flip(); while (block.hasRemaining()) f.write(block); }
            aside("written in " + ms(began) + " ms"); System.out.println("size " + f.size() + " position " + f.position());
            int wrong = 0; ByteBuffer b = ByteBuffer.allocate(16);
            for (long at : new long[] { 0, (1L << 31) - 8, 1L << 31, (1L << 32) - 8, 1L << 32, (1L << 32) + 8, size - 8 }) if (at < size) { b.clear().limit(8); f.read(b, at); if (b.getLong(0) != at) { wrong++; System.out.println("at " + at + " stands " + b.getLong(0)); } }
            System.out.println("wrong " + wrong);
            f.truncate(size - 3); System.out.println("cut to " + f.size());
        }
        try (RandomAccessFile r = new RandomAccessFile(file.toFile(), "rw")) { r.seek(r.length() - 5); System.out.println("last " + r.read()); r.seek(size + 100); r.writeInt(7); System.out.println("grown to " + r.length()); }
        System.out.println("File.length " + file.toFile().length()); Files.delete(file);
    }

    /** Until the disk is full, `most` MB at most; then all gone, and the program writes on. */
    static void fill(Path dir, int most) throws Throwable {
        Files.createDirectories(dir); int n = 0; byte[] mb = new byte[1 << 20]; new Random(5).nextBytes(mb); String said = "not full";
        try { for (; n < most; n++) Files.write(dir.resolve("b" + n), mb); } catch (IOException e) { said = e.getClass().getName() + ": " + e.getMessage(); }
        aside("after " + n + " MB: " + said); System.out.println(said.replaceAll("/.*?: ", ""));
        try { Files.writeString(dir.resolve("small"), "small"); System.out.println("a small one fits"); } catch (IOException e) { aside("small: " + e); }
        int whole = 0; for (int i = 0; i < n; i += 37) if (Arrays.equals(Files.readAllBytes(dir.resolve("b" + i)), mb)) whole++; System.out.println("damaged " + ((n + 36) / 37 - whole));
        try (var s = Files.list(dir)) { for (Path p : s.toList()) Files.delete(p); }
        Files.write(dir.resolve("after"), mb); System.out.println("after room was made: " + Files.size(dir.resolve("after"))); Files.delete(dir.resolve("after"));
    }

    /** One method of nearly 64 KB, which makes one very large function: more than an engine likes. */
    static void bigMethod(int ops) throws Throwable {
        byte[] c = ClassFile.of().build(ClassDesc.of("Big"), k -> k.withMethodBody("all", III, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, b -> { for (int i = 0; i < ops; i++) b.iload(0).loadConstant(i * 7 + 200000).iadd().iload(1).ixor().istore(0); b.iload(0).ireturn(); }));
        MethodHandle h = all(new Own().of("Big", c)); int want = 0, got = 0; for (int r = 0; r < 2000; r++) { int x = r; if (r % 200 == 0) { for (int i = 0; i < ops; i++) x = (x + i * 7 + 200000) ^ 9; want += x; got += (int) h.invokeExact(r, 9); } else { int unused = (int) h.invokeExact(r, 9); } }
        System.out.println("right " + (want == got));
    }

    /** Read once, at the end of a run: code nothing has compiled before. */
    static final class Fresh {
        final String s; int i; Fresh(String s) { this.s = s; }
        Object value() {
            char c = s.charAt(i);
            if (c == '{') { Map<String, Object> m = new TreeMap<>(); i++; while (s.charAt(i) != '}') { if (s.charAt(i) == ',') i++; String k = (String) value(); i++; m.put(k, value()); } i++; return m; }
            if (c == '[') { List<Object> l = new LinkedList<>(); i++; while (s.charAt(i) != ']') { if (s.charAt(i) == ',') i++; l.add(value()); } i++; return l; }
            if (c == '"') { StringBuilder b = new StringBuilder(); i++; while ((c = s.charAt(i++)) != '"') b.append(c); return b.toString(); }
            long n = 0; while (i < s.length() && Character.isDigit(s.charAt(i))) n = n * 10 + s.charAt(i++) - '0'; return n;
        }
    }
}
