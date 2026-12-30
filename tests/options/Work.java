import java.io.*;
import java.lang.invoke.*;
import java.lang.ref.*;
import java.lang.reflect.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import java.util.stream.*;

// A little of all that the virtual machine does, for a run under any option: every answer is the same whatever the option.
// Each line of an answer has "@= ", since options such as -Xlog print beside them.
public class Work {
    static void say(String s) { System.out.println("@= " + s); }

    interface Shape { double area(); }
    record Circle(double r) implements Shape { public double area() { return 3 * r * r; } }
    record Box(double a, double b) implements Shape { public double area() { return a * b; } }
    enum Kind { A, B { @Override int n() { return 7; } }; int n() { return 3; } }

    static final class Node { Node left, right; int value; Node(int v) { value = v; } }
    static Node tree(int depth, int v) {
        Node n = new Node(v);
        if (depth > 0) { n.left = tree(depth - 1, 2 * v); n.right = tree(depth - 1, 2 * v + 1); }
        return n;
    }
    static long sum(Node n) { return n == null ? 0 : n.value + sum(n.left) + sum(n.right); }

    static int deep(int n) { return n == 0 ? 0 : 1 + deep(n - 1); }
    static int endless(int n) { return endless(n + 1) + 1; }

    static int shared;
    static synchronized void add() { shared++; }

    static long graph(int seed) {
        // The graph changes under the collector: old objects take young ones, and lose them again.
        Random random = new Random(seed);
        Object[][] table = new Object[257][];
        long check = 0;
        for (int i = 0; i < 60_000; i++) {
            Object[] made = new Object[1 + random.nextInt(12)];
            made[0] = i;
            Object[] other = table[random.nextInt(table.length)];
            if (other != null) {
                if (made.length > 1) made[1] = other[0];
                if (other.length > 2) other[2] = made;
                check += (Integer) other[0];
            }
            table[random.nextInt(table.length)] = made;
        }
        for (Object[] row : table) if (row != null) for (Object o : row) check = check * 31 + (o instanceof Integer n ? n : o == null ? 1 : ((Object[]) o).length);
        return check;
    }

    public static void main(String[] args) throws Throwable {
        long a = 1; int b = 7; double d = 0; float f = 1;
        for (int i = 1; i < 300_000; i++) { a = a * 6364136223846793005L + i; b ^= (int) (a >>> 33) / (i % 13 + 1); d += (a >> 40) / 3.0; f = f * 0.999f + i % 5; }
        say("numbers " + a + " " + b + " " + d + " " + f);

        say("tree " + sum(tree(14, 1)));
        say("graph " + graph(1) + " " + graph(2));

        List<Shape> shapes = new ArrayList<>();
        for (int i = 0; i < 5000; i++) shapes.add(i % 3 == 0 ? new Circle(i) : new Box(i, 2));
        double area = 0; for (int round = 0; round < 10; round++) for (Shape s : shapes) area += s.area();
        say("shapes " + area + " " + Kind.A.n() + Kind.B.n() + " " + new Box(1, 2));

        Map<String, Integer> words = new TreeMap<>();
        for (int i = 0; i < 20_000; i++) words.merge("w" + (i * 7919 % 101), i, Integer::sum);
        say("words " + words.size() + " " + words.hashCode());
        say("stream " + IntStream.range(0, 10_000).filter(i -> i % 3 == 0).mapToObj(Integer::toString).collect(Collectors.joining()).hashCode());

        int caught = 0;
        for (int i = 0; i < 3000; i++) {
            try {
                switch (i % 5) {
                    case 0 -> ((Object) args).toString().charAt(-1);
                    case 1 -> System.out.println(new int[1][0].length / (i - i));
                    case 2 -> { Object o = "x"; System.out.println((Integer) o); }
                    case 3 -> { int[] x = null; x[0] = i; }
                    default -> throw new IOException("of " + i);
                }
            } catch (IndexOutOfBoundsException e) { caught += 1;
            } catch (ArithmeticException e) { caught += 10;
            } catch (ClassCastException e) { caught += 100;
            } catch (NullPointerException e) { caught += 1000;
            } catch (IOException e) { caught += e.getStackTrace()[0].getMethodName().length(); }
        }
        say("caught " + caught);

        say("deep " + deep(1500));
        try { endless(0); say("no end"); } catch (StackOverflowError e) { say("overflow"); }
        say("deep again " + deep(1500));

        ExecutorService pool = Executors.newFixedThreadPool(3);
        AtomicLong atomic = new AtomicLong(); ConcurrentHashMap<Integer, Integer> map = new ConcurrentHashMap<>();
        List<Future<Long>> parts = new ArrayList<>();
        for (int t = 0; t < 6; t++) {
            int id = t;
            parts.add(pool.submit(() -> { for (int i = 0; i < 4000; i++) { add(); atomic.addAndGet(i); map.merge(i % 97, 1, Integer::sum); } return graph(id); }));
        }
        long all = 0; for (Future<Long> p : parts) all += p.get();
        pool.shutdown(); say("threads " + pool.awaitTermination(60, TimeUnit.SECONDS) + " " + shared + " " + atomic + " " + map.values().stream().mapToInt(i -> i).sum() + " " + all);

        Object monitor = new Object(); boolean[] told = new boolean[1];
        Thread waiter = new Thread(() -> { synchronized (monitor) { while (!told[0]) try { monitor.wait(); } catch (InterruptedException e) { return; } } });
        waiter.start(); synchronized (monitor) { told[0] = true; monitor.notifyAll(); } waiter.join();
        say("waiter " + waiter.getState());

        MethodHandle concat = MethodHandles.lookup().findVirtual(String.class, "concat", MethodType.methodType(String.class, String.class));
        String text = ""; for (int i = 0; i < 400; i++) text = (String) concat.invokeExact(text, "é" + i);
        say("handles " + text.hashCode() + " " + text.getBytes(StandardCharsets.UTF_8).length);
        Method m = Work.class.getDeclaredMethod("deep", int.class); int reflected = 0; for (int i = 0; i < 500; i++) reflected += (Integer) m.invoke(null, i % 5);
        say("reflection " + reflected);
        Function<Object, String> proxy = (Function<Object, String>) Proxy.newProxyInstance(Work.class.getClassLoader(), new Class<?>[] {Function.class}, (p, method, x) -> method.getName() + x[0]);
        say("proxy " + proxy.apply(5));

        ReferenceQueue<Object> queue = new ReferenceQueue<>();
        WeakReference<Object> weak = new WeakReference<>(new byte[1000], queue); SoftReference<Object> soft = new SoftReference<>("kept" + args.length);
        for (int i = 0; i < 50 && weak.get() != null; i++) { System.gc(); Thread.sleep(5); }
        say("references " + (weak.get() == null) + " " + soft.get());

        ByteBuffer direct = ByteBuffer.allocateDirect(1 << 16).order(ByteOrder.BIG_ENDIAN); while (direct.remaining() >= 8) direct.putLong(direct.position() * 31L);
        direct.flip(); long read = 0; while (direct.hasRemaining()) read = read * 3 + direct.getInt();
        Path file = Path.of("work.txt"); Files.write(file, List.of("one", "two", "three")); say("files " + read + " " + Files.readAllLines(file)); Files.delete(file);

        byte[][] blocks = new byte[40][]; long bytes = 0;
        for (int i = 0; i < 400; i++) { byte[] x = blocks[i % 40] = new byte[200_000]; x[i] = 1; for (int j = 0; j < x.length; j += 1000) bytes += x[j] + j; }
        say("large " + bytes);
        int[] copy = new int[50_000]; for (int i = 0; i < copy.length; i++) copy[i] = (i * 7919) ^ i; Arrays.sort(copy); System.arraycopy(copy, 0, copy, 1, copy.length - 1);
        say("sorted " + Arrays.hashCode(copy) + " " + Arrays.asList(copy.clone().length, 1));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> say("hook")));
        say("end");
    }
}
