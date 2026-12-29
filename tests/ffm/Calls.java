// java.lang.foreign: every carrier type down and up, many arguments, variadic calls, errno, critical functions, upcalls from
// another thread of Java and of C, arenas of every kind closed while in use, what a closed one says.
// native: libcalls.so calls.c
// release: 25
import java.lang.foreign.*;
import java.lang.invoke.*;
import java.util.*;
import java.util.concurrent.*;
import static java.lang.foreign.ValueLayout.*;

public class Calls {
    static final Linker L = Linker.nativeLinker();
    static SymbolLookup lib;
    static final MethodHandles.Lookup ME = MethodHandles.lookup();

    static MethodHandle down(String name, FunctionDescriptor d, Linker.Option... o) {
        return L.downcallHandle(lib.find(name).orElseGet(() -> L.defaultLookup().find(name).orElseThrow()), d, o);
    }
    static MemorySegment up(Arena a, String name, Class<?> r, FunctionDescriptor d, Class<?>... p) throws Exception {
        return L.upcallStub(ME.findStatic(Calls.class, name, MethodType.methodType(r, p)), d, a);
    }

    public static int twice(int x) { return 2 * x; }
    public static int compare(MemorySegment a, MemorySegment b) { return Integer.compare(a.get(JAVA_INT, 0), b.get(JAVA_INT, 0)); }
    public static int thrower(int x) { throw new IllegalStateException("from the upcall"); }
    public static long wide(byte b, short s, char c, int i, long l, float f, double d, boolean z, MemorySegment p) {
        return b + 3L * s + 5L * c + 7L * i + 11 * l + (long) (13 * f) + (long) (17 * d) + (z ? 19 : 23) + p.address() % 29;
    }
    public static double sum20(int a, double b, int c, double d, int e, double f, long g, float h, long i, float j, int k, double l, byte m, short n, int o, long p, double q, float r, int s, long t) {
        return a + b * 2 + c * 3 + d * 4 + e * 5 + f * 6 + g * 7 + h * 8 + i * 9 + j * 10 + k * 11 + l * 12 + m * 13 + n * 14 + o * 15 + p * 16 + q * 17 + r * 18 + s * 19 + t * 20;
    }
    public static byte nb(byte x) { return (byte) (x + 1); }
    public static short ns(short x) { return (short) (x + 1); }
    public static char nc(char x) { return (char) (x + 1); }
    public static boolean nz(boolean x) { return !x; }
    public static float nf(float x) { return x * 3; }
    public static long nl(long x) { return x * 3; }
    public static double nd(double x) { return x / 3; }
    public static void nv(int x) { seen += x; }
    static volatile long seen;
    public static MemorySegment np(MemorySegment p) { return p.address() == 0 ? p : MemorySegment.ofAddress(p.address() + 4); }
    static int depth;
    public static int recurse(int n) {
        try { return n == 0 ? 0 : (int) REC.invokeExact(n - 1, REC_UP) + 1; } catch (Throwable t) { throw new Error(t); }
    }
    static MethodHandle REC;
    static MemorySegment REC_UP;

    public static void main(String[] args) throws Throwable {
        System.loadLibrary("calls");
        lib = SymbolLookup.loaderLookup();
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 3000;
        try (Arena a = Arena.ofConfined()) {
            carriers(a, rounds);
            upcalls(a, rounds);
            variadic(a, rounds);
            errno(a, rounds);
            critical(a, rounds);
            libc(a, rounds);
        }
        arenas();
        System.out.println("end");
    }

    static void carriers(Arena a, int rounds) throws Throwable {
        Object[][] t = {{"b", JAVA_BYTE, byte.class}, {"s", JAVA_SHORT, short.class}, {"c", JAVA_CHAR, char.class}, {"z", JAVA_BOOLEAN, boolean.class},
            {"f", JAVA_FLOAT, float.class}, {"l", JAVA_LONG, long.class}, {"d", JAVA_DOUBLE, double.class}};
        for (Object[] one : t) {
            String k = (String) one[0];
            ValueLayout v = (ValueLayout) one[1];
            Class<?> c = (Class<?>) one[2];
            MethodHandle h = down("id_" + k, FunctionDescriptor.of(v, v));
            MethodHandle call = down("call_" + k, FunctionDescriptor.of(v, ADDRESS, v));
            MemorySegment u = up(a, "n" + k, c, FunctionDescriptor.of(v, v), c);
            Object x = switch (k) { case "b" -> (byte) -100; case "s" -> (short) -30000; case "c" -> (char) 65000; case "z" -> true; case "f" -> -2.5f; case "l" -> -5_000_000_000L; default -> 1e300; };
            Object first = h.invokeWithArguments(x), back = call.invokeWithArguments(u, x);
            for (int r = 0; r < rounds; r++) {
                if (!h.invokeWithArguments(x).equals(first) || !call.invokeWithArguments(u, x).equals(back)) throw new AssertionError(k);
            }
            System.out.println(k + " " + (first instanceof Character ch ? (int) ch : first) + " " + (back instanceof Character ch ? (int) ch : back));
        }
        // Exact invocations, so that the handles are compiled as such.
        MethodHandle ib = down("id_b", FunctionDescriptor.of(JAVA_BYTE, JAVA_BYTE)), is = down("id_s", FunctionDescriptor.of(JAVA_SHORT, JAVA_SHORT));
        MethodHandle il = down("id_l", FunctionDescriptor.of(JAVA_LONG, JAVA_LONG)), id = down("id_d", FunctionDescriptor.of(JAVA_DOUBLE, JAVA_DOUBLE));
        MethodHandle iz = down("id_z", FunctionDescriptor.of(JAVA_BOOLEAN, JAVA_BOOLEAN)), iff = down("id_f", FunctionDescriptor.of(JAVA_FLOAT, JAVA_FLOAT));
        long sum = 0;
        for (int i = 0; i < 100000; i++) sum = sum * 31 + (byte) ib.invokeExact((byte) i) + (short) is.invokeExact((short) i) + (long) il.invokeExact(i * 1234567891011L) + (long) (double) id.invokeExact(i * 0.5) + ((boolean) iz.invokeExact((i & 1) != 0) ? 1 : 0) + (long) (float) iff.invokeExact(i * 1.5f);
        System.out.println("exact " + sum);
        MethodHandle wide = down("call_wide", FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_LONG));
        MemorySegment wu = up(a, "wide", long.class, FunctionDescriptor.of(JAVA_LONG, JAVA_BYTE, JAVA_SHORT, JAVA_CHAR, JAVA_INT, JAVA_LONG, JAVA_FLOAT, JAVA_DOUBLE, JAVA_BOOLEAN, ADDRESS),
                byte.class, short.class, char.class, int.class, long.class, float.class, double.class, boolean.class, MemorySegment.class);
        MethodHandle s20 = down("call_sum20", FunctionDescriptor.of(JAVA_DOUBLE, ADDRESS, JAVA_INT));
        MemorySegment su = up(a, "sum20", double.class, FunctionDescriptor.of(JAVA_DOUBLE, JAVA_INT, JAVA_DOUBLE, JAVA_INT, JAVA_DOUBLE, JAVA_INT, JAVA_DOUBLE, JAVA_LONG, JAVA_FLOAT, JAVA_LONG, JAVA_FLOAT, JAVA_INT, JAVA_DOUBLE, JAVA_BYTE, JAVA_SHORT, JAVA_INT, JAVA_LONG, JAVA_DOUBLE, JAVA_FLOAT, JAVA_INT, JAVA_LONG),
                int.class, double.class, int.class, double.class, int.class, double.class, long.class, float.class, long.class, float.class, int.class, double.class, byte.class, short.class, int.class, long.class, double.class, float.class, int.class, long.class);
        long w = 0;
        double d = 0;
        for (int i = 0; i < rounds; i++) { w = w * 31 + (long) wide.invokeExact(wu, (long) i * 977); d = d / 3 + (double) s20.invokeExact(su, i); }
        System.out.println("wide " + w + " sum20 " + d);
        MethodHandle cv = down("call_v", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT));
        MemorySegment vu = L.upcallStub(ME.findStatic(Calls.class, "nv", MethodType.methodType(void.class, int.class)), FunctionDescriptor.ofVoid(JAVA_INT), a);
        for (int i = 0; i < rounds; i++) cv.invokeExact(vu, i);
        System.out.println("void " + seen);
        MethodHandle cp = down("call_p", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
        MemorySegment pu = up(a, "np", MemorySegment.class, FunctionDescriptor.of(ADDRESS, ADDRESS), MemorySegment.class);
        MemorySegment p = a.allocate(16);
        System.out.println("pointer " + (((MemorySegment) cp.invokeExact(pu, p)).address() - p.address()) + " " + ((MemorySegment) cp.invokeExact(pu, MemorySegment.NULL)).address()
                + " " + ((MemorySegment) cp.invokeExact(pu, MemorySegment.NULL)).byteSize());
    }

    static void upcalls(Arena a, int rounds) throws Throwable {
        MethodHandle apply = down("apply", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT));
        MemorySegment tw = up(a, "twice", int.class, FunctionDescriptor.of(JAVA_INT, JAVA_INT), int.class);
        long sum = 0;
        for (int i = 0; i < 100000; i++) sum += (int) apply.invokeExact(tw, i);
        System.out.println("upcalls " + sum);
        MethodHandle qsort = down("qsort", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT, JAVA_INT, ADDRESS));
        MemorySegment cmp = up(a, "compare", int.class, FunctionDescriptor.of(JAVA_INT, ADDRESS.withTargetLayout(JAVA_INT), ADDRESS.withTargetLayout(JAVA_INT)), MemorySegment.class, MemorySegment.class);
        Random rnd = new Random(1);
        MemorySegment arr = a.allocate(JAVA_INT, 10000);
        for (int r = 0; r < 5; r++) {
            for (int i = 0; i < 10000; i++) arr.setAtIndex(JAVA_INT, i, rnd.nextInt());
            // size_t is int or long; both are given the same way here through the C wrapper.
            down("sort_ints", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT, ADDRESS)).invokeExact(arr, 10000, cmp);
            long h = 0;
            for (int i = 0; i < 10000; i++) h = h * 31 + arr.getAtIndex(JAVA_INT, i);
            System.out.println("sorted " + h);
        }
        // From other threads of Java, at once: a stub of an arena those threads may use.
        MemorySegment shared = up(Arena.ofAuto(), "twice", int.class, FunctionDescriptor.of(JAVA_INT, JAVA_INT), int.class);
        ExecutorService ex = Executors.newFixedThreadPool(8);
        List<Future<Long>> fs = new ArrayList<>();
        for (int t = 0; t < 8; t++) fs.add(ex.submit(() -> { long s = 0; try { for (int i = 0; i < 20000; i++) s += (int) apply.invokeExact(shared, i); } catch (Throwable e) { throw new Error(e); } return s; }));
        long all = 0;
        for (Future<Long> f : fs) all += f.get();
        ex.shutdown();
        System.out.println("from 8 threads " + all);
        for (int i = 0; i < 200; i++) Thread.ofVirtual().start(() -> { try { if ((int) apply.invokeExact(shared, 21) != 42) throw new AssertionError(); } catch (Throwable e) { throw new Error(e); } }).join();
        System.out.println("from virtual threads");
        // From threads C makes, which attach on their own.
        MethodHandle other = down("apply_on_threads", FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_INT, JAVA_INT));
        for (int i = 0; i < 20; i++) if ((long) other.invokeExact(shared, 4, 100) != 39600L) throw new AssertionError((long) other.invokeExact(shared, 4, 100));
        System.out.println("from threads of C " + (long) other.invokeExact(shared, 8, 20000));
        REC = down("recurse_c", FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS));
        REC_UP = up(a, "recurse", int.class, FunctionDescriptor.of(JAVA_INT, JAVA_INT), int.class);
        System.out.println("recursion " + recurse(10) + " " + recurse(200));
        // A confined upcall stub closed: its call is refused.
        Arena gone = Arena.ofConfined();
        MemorySegment dead = up(gone, "twice", int.class, FunctionDescriptor.of(JAVA_INT, JAVA_INT), int.class);
        gone.close();
        try { int r = (int) apply.invokeExact(dead, 1); System.out.println("called a closed stub " + r); }
        catch (IllegalStateException e) { System.out.println("closed stub: IllegalStateException"); }
    }

    static void variadic(Arena a, int rounds) throws Throwable {
        MethodHandle sum = down("sum_va", FunctionDescriptor.of(JAVA_DOUBLE, ADDRESS, JAVA_INT, JAVA_LONG, JAVA_DOUBLE, ADDRESS, JAVA_INT), Linker.Option.firstVariadicArg(1));
        MemorySegment out = a.allocate(200);
        MethodHandle fmt = down("snprintf", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, JAVA_LONG, JAVA_DOUBLE, ADDRESS), Linker.Option.firstVariadicArg(3));
        MemorySegment f = a.allocateFrom("%d %lld %.3f %s|"), s = a.allocateFrom("str\u00e9"), types = a.allocateFrom("ildsi");
        double total = 0;
        long len = 0;
        for (int i = 0; i < rounds; i++) {
            total += (double) sum.invokeExact(types, i, 1L << 40, 0.25 * i, s, 7);
            len += (int) fmt.invokeExact(out, 200, f, i, -3_000_000_000L * i, i / 7.0, s);
        }
        System.out.println("variadic " + total + " " + len + " " + out.getString(0));
        MethodHandle printf = down("printf", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_DOUBLE, JAVA_LONG), Linker.Option.firstVariadicArg(1));
        MethodHandle flush = down("flush_all", FunctionDescriptor.ofVoid());
        System.out.flush();
        int n = (int) printf.invokeExact(a.allocateFrom("printf says %d %g %lld\n"), 42, 0.125, -1L);
        flush.invokeExact();
        System.out.println("printf wrote " + n);
    }

    static void errno(Arena a, int rounds) throws Throwable {
        Linker.Option cap = Linker.Option.captureCallState("errno");
        StructLayout layout = Linker.Option.captureStateLayout();
        VarHandle errno = layout.varHandle(MemoryLayout.PathElement.groupElement("errno"));
        MethodHandle set = down("set_errno", FunctionDescriptor.of(JAVA_INT, JAVA_INT), cap);
        MethodHandle open = down("open_it", FunctionDescriptor.of(JAVA_INT, ADDRESS), cap);
        MethodHandle strerror = down("error_text", FunctionDescriptor.of(ADDRESS.withTargetLayout(MemoryLayout.sequenceLayout(200, JAVA_BYTE)), JAVA_INT));
        MemorySegment state = a.allocate(layout);
        long h = 0;
        for (int i = 0; i < 20000; i++) { int r = (int) set.invokeExact(state, i % 100); h = h * 31 + r + (int) errno.get(state, 0L); }
        System.out.println("errno " + h);
        // The number of an error is the system's; its words are what a program shows.
        int r = (int) open.invokeExact(state, a.allocateFrom("/no/such/file"));
        System.out.println("open " + r + " " + ((MemorySegment) strerror.invokeExact((int) errno.get(state, 0L))).getString(0));
        System.out.println("states " + (Linker.Option.captureStateLayout().byteSize() >= 4));
    }

    static void critical(Arena a, int rounds) throws Throwable {
        for (boolean heap : new boolean[] {false, true}) {
            MethodHandle sum = down("sum_ints", FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_INT), Linker.Option.critical(heap));
            MethodHandle fill = down("fill_ints", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT), Linker.Option.critical(heap));
            int[] ints = new int[1000];
            MemorySegment seg = heap ? MemorySegment.ofArray(ints) : a.allocate(JAVA_INT, 1000);
            long h = 0;
            for (int i = 0; i < rounds; i++) {
                fill.invokeExact(seg.asSlice((i % 10) * 4), 1000 - i % 10);
                h = h * 31 + (long) sum.invokeExact(seg, 1000);
                if (i % 500 == 0) System.gc();
            }
            System.out.println("critical heap=" + heap + " " + h + (heap ? " " + ints[5] + " " + ints[999] : ""));
        }
    }

    static void libc(Arena a, int rounds) throws Throwable {
        SymbolLookup std = L.defaultLookup();
        MethodHandle strlen = L.downcallHandle(std.find("strlen").orElseThrow(), FunctionDescriptor.of(JAVA_INT, ADDRESS));
        long n = 0;
        for (int i = 0; i < 20000; i++) try (Arena in = Arena.ofConfined()) { n += (int) strlen.invokeExact(in.allocateFrom("x".repeat(i % 50) + "\u4e16")); }
        System.out.println("strlen " + n);
        for (String name : new String[] {"abs", "atoi", "getpid", "getenv", "malloc", "free", "memcpy", "memset", "strtol", "qsort", "bsearch", "fopen", "fread", "fwrite", "fclose", "time", "clock_gettime", "isatty", "write", "sin", "sqrt", "pow", "rand", "snprintf", "vsnprintf", "sscanf", "no_such_function"})
            if (std.find(name).isEmpty()) System.out.println("not found: " + name);
        System.out.println("looked up");
        MethodHandle pow = L.downcallHandle(std.find("pow").orElseThrow(), FunctionDescriptor.of(JAVA_DOUBLE, JAVA_DOUBLE, JAVA_DOUBLE));
        double s = 0;
        for (int i = 0; i < 100000; i++) s += (double) pow.invokeExact(1.0001, (double) i % 100);
        System.out.println("pow " + s);
        MethodHandle getenv = L.downcallHandle(std.find("getenv").orElseThrow(), FunctionDescriptor.of(ADDRESS, ADDRESS));
        MemorySegment home = ((MemorySegment) getenv.invokeExact(a.allocateFrom("HOME"))).reinterpret(1000);
        System.out.println("getenv HOME matches " + home.getString(0).equals(System.getenv("HOME")));
    }

    static void arenas() throws Throwable {
        for (Arena a : new Arena[] {Arena.ofConfined(), Arena.ofShared(), Arena.ofAuto(), Arena.global()}) {
            MemorySegment s = a.allocate(64, 8);
            s.set(JAVA_LONG, 8, 7);
            String closed;
            try { a.close(); closed = "closed"; } catch (UnsupportedOperationException e) { closed = "cannot close"; }
            try { closed += " " + s.get(JAVA_LONG, 8); } catch (IllegalStateException e) { closed += " IllegalStateException"; }
            System.out.println("arena " + closed + " alive " + s.scope().isAlive());
        }
        try (Arena a = Arena.ofConfined()) {
            MemorySegment s = a.allocate(8);
            Thread t = new Thread(() -> {
                try { s.get(JAVA_INT, 0); System.out.println("read from another thread"); }
                catch (WrongThreadException e) { System.out.println("confined: WrongThreadException"); }
                try { a.close(); } catch (WrongThreadException e) { System.out.println("close: WrongThreadException"); }
            });
            t.start(); t.join();
        }
        // A shared arena closed while threads run compiled loops over it: each gets the exception, none reads freed memory.
        for (int round = 0; round < 30; round++) {
            Arena a = Arena.ofShared();
            MemorySegment s = a.allocate(JAVA_INT, 4096);
            for (int i = 0; i < 4096; i++) s.setAtIndex(JAVA_INT, i, 1);
            Thread[] ts = new Thread[3];
            CountDownLatch in = new CountDownLatch(ts.length);
            long[] bad = new long[ts.length];
            for (int k = 0; k < ts.length; k++) {
                int me = k;
                (ts[k] = new Thread(() -> {
                    boolean first = true;
                    try {
                        for (;;) {
                            long sum = 0;
                            for (int i = 0; i < 4096; i++) sum += s.getAtIndex(JAVA_INT, i);
                            if (sum != 4096) bad[me]++;
                            if (first) { in.countDown(); first = false; }
                        }
                    } catch (IllegalStateException e) {}
                })).start();
            }
            in.await();
            a.close();
            for (Thread t : ts) t.join();
            if (bad[0] + bad[1] + bad[2] != 0) System.out.println("read something else " + Arrays.toString(bad));
        }
        System.out.println("shared closed under readers");
        // While a native call holds it, it cannot be closed.
        MethodHandle apply = down("apply_ptr", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS));
        try (Arena keep = Arena.ofConfined()) {
            Arena a = Arena.ofShared();
            MemorySegment s = a.allocate(8);
            HELD = a;
            MemorySegment u = up(keep, "closer", int.class, FunctionDescriptor.of(JAVA_INT, ADDRESS), MemorySegment.class);
            System.out.println("close while held " + (int) apply.invokeExact(u, s));
            a.close();
            System.out.println("closed after");
        }
    }
    static Arena HELD;
    public static int closer(MemorySegment p) {
        try { HELD.close(); return 1; } catch (IllegalStateException e) { return 2; }
    }
}
