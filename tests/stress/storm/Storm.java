// release: 27
// timeout: 200
// args: 40 20 1 no
// vm: -Xmn6m
// Threads that at once run, compile, compile again, load and drop classes, collect, throw, overflow their stacks and hold locks. Each knows its own answers.
// Storm <threads> <seconds> <seed> <redefine: yes or no>. What it did goes to standard error. With `yes` a thread gives a class other methods half way
// through, after which everything is interpreted: that needs the jar as an agent (Storm starts one more Java for it by itself).
import java.io.*;
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.instrument.*;
import java.lang.ref.*;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.jar.*;
import static java.lang.constant.ConstantDescs.*;

public class Storm {
  public interface Op { int apply(int x); default int twice(int x) { return apply(apply(x)); } }
  static final AtomicLong wrong = new AtomicLong();
  static final LongAdder[] done = new LongAdder[12]; static { for (int i = 0; i < done.length; i++) done[i] = new LongAdder(); }
  static void bad(String what) { if (wrong.incrementAndGet() < 20) System.out.println("WRONG " + what); }
  static void same(String what, long got, long want) { if (got != want) bad(what + ": " + got + ", not " + want); }

  // ---- classes made as it runs ----
  static final AtomicInteger number = new AtomicInteger();
  static class Loader extends ClassLoader { Loader() { super(Storm.class.getClassLoader()); } Class<?> define(String n, byte[] b) { return defineClass(n, b, 0, b.length); } }
  static final ClassDesc OP = ClassDesc.ofDescriptor(Op.class.descriptorString());
  static final MethodTypeDesc INT = MethodTypeDesc.of(CD_int, CD_int);
  /** apply(x) = x * k + c, loop(n) goes round n times, START is made by its initialiser with a loop. */
  static Class<?> made(int k, int c, Loader l) {
    String n = "Made" + number.incrementAndGet(); ClassDesc me = ClassDesc.of(n);
    return l.define(n, ClassFile.of().build(me, b -> b.withFlags(ClassFile.ACC_PUBLIC).withInterfaceSymbols(OP).withField("START", CD_int, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC)
      .withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_())
      .withMethodBody(CLASS_INIT_NAME, MTD_void, ClassFile.ACC_STATIC, x -> x.loadConstant(300).invokestatic(me, "loop", INT).putstatic(me, "START", CD_int).return_())
      .withMethodBody("apply", INT, ClassFile.ACC_PUBLIC, x -> x.iload(1).loadConstant(k).imul().loadConstant(c).iadd().ireturn())
      .withMethodBody("loop", INT, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> { Label top = x.newLabel(), end = x.newLabel();
        x.loadConstant(k).istore(1).iconst_0().istore(2).labelBinding(top).iload(2).iload(0).if_icmpge(end)
         .iload(1).loadConstant(31).imul().iload(2).iadd().loadConstant(c).ixor().istore(1).iinc(2, 1).goto_(top).labelBinding(end).iload(1).ireturn(); })));
  }
  static int loop(int k, int c, int n) { int s = k; for (int i = 0; i < n; i++) s = s * 31 + i ^ c; return s; }
  static void classes(Random r) throws Exception {
    int k = r.nextInt() | 1, c = r.nextInt(1000); Class<?> made = made(k, c, new Loader());
    same("an initialiser", (int) made.getField("START").get(null), loop(k, c, 300));
    Op op = (Op) made.getDeclaredConstructor().newInstance(); int x = r.nextInt(), y = x, rounds = r.nextInt(600);
    for (int i = 0; i < rounds; i++) { x = op.apply(x); y = y * k + c; } same("a new receiver", x, y);
    Method m = made.getMethod("loop", int.class); int n = r.nextInt(5000); same("a new loop", (int) m.invoke(null, n), loop(k, c, n));
    int at = r.nextInt(shared.length()); shared.set(at, new Held(op, k, c));
  }

  // ---- receivers that come and go at the same places ----
  record Held(Op op, int k, int c) { }
  static final AtomicReferenceArray<Held> shared = new AtomicReferenceArray<>(24);
  static int through(Op op, int x) { return op.apply(x) + op.twice(x); }
  static void receivers(Random r) {
    for (int i = 0; i < 400; i++) { Held h = shared.get(r.nextInt(shared.length())); if (h == null) continue;
      int x = r.nextInt(), once = x * h.k + h.c; same("a shared receiver", through(h.op, x), once + (once * h.k + h.c)); }
  }

  // ---- loops many threads are in ----
  static int work(int[] a, int seed, int n) { int s = seed; for (int i = 0; i < n; i++) { int at = (s ^ i) & a.length - 1; a[at] += i; s += a[at] * 7; if ((i & 1023) == 1023) s = rare(s, i); } return s; }
  static int rare(int s, int i) { return switch (i >> 10 & 7) { case 0 -> s + 1; case 1 -> s ^ 3; case 2 -> Integer.rotateLeft(s, 3); case 3 -> s - i; case 4 -> Math.floorMod(s, 1000003); case 5 -> s * 3; case 6 -> ~s; default -> Integer.reverse(s); }; }
  static void loops(Random r) { int seed = r.nextInt(), n = r.nextInt(12000); same("the same loop twice", work(new int[64], seed, n), work(new int[64], seed, n)); }

  // ---- locks ----
  static final Object[] locks = new Object[8]; static final ReentrantLock[] others = new ReentrantLock[8]; static final long[] one = new long[16], two = new long[16];
  static { for (int i = 0; i < 8; i++) { locks[i] = new Object(); others[i] = new ReentrantLock(); } }
  static final LongAdder[] held = new LongAdder[16]; static { for (int i = 0; i < 16; i++) held[i] = new LongAdder(); }
  static void locks(Random r) {
    for (int i = 0; i < 200; i++) { int n = r.nextInt(8);
      synchronized (locks[n]) { if (one[n] != two[n]) bad("a lock let two in"); one[n]++; if ((i & 31) == 0) deep(locks[n], 20); two[n]++; } held[n].increment();
      others[n].lock(); try { if (one[n + 8] != two[n + 8]) bad("a ReentrantLock let two in"); one[n + 8]++; two[n + 8]++; } finally { others[n].unlock(); } held[n + 8].increment(); }
  }
  static int deep(Object lock, int n) { synchronized (lock) { return n == 0 ? 0 : 1 + deep(lock, n - 1); } }

  // ---- exceptions and the ends of stacks ----
  static final class Thrown extends RuntimeException { final int n; Thrown(int n) { super(null, null, (n & 3) == 0, (n & 3) == 0); this.n = n; } }
  static int thrower(int depth, int n, int[] left) { try { if (depth == 0) throw new Thrown(n); return thrower(depth - 1, n, left) + 1; } finally { left[0]++; } }
  static void exceptions(Random r) {
    for (int i = 0; i < 100; i++) { int d = r.nextInt(30), n = r.nextInt(); int[] left = new int[1];
      try { thrower(d, n, left); bad("nothing thrown"); } catch (Thrown t) { same("what was thrown", t.n, n); } same("finally", left[0], d + 1);
      Object o = i % 3 == 0 ? null : i % 3 == 1 ? "s" : new int[1];
      try { int l = ((int[]) o).length; int x = ((int[]) o)[l]; bad("no exception " + x); }
      catch (NullPointerException e) { if (o != null) bad("null"); } catch (ClassCastException e) { if (!(o instanceof String)) bad("cast"); } catch (ArrayIndexOutOfBoundsException e) { if (!(o instanceof int[])) bad("index"); } }
  }
  static int down(Object lock, int[] in) { synchronized (lock) { in[0]++; return down(lock, in) + 1; } }
  static void overflow(Random r) {
    Object lock = new Object(); int[] in = new int[1];
    try { down(lock, in); bad("no end"); } catch (StackOverflowError e) { if (in[0] < 100) bad("a stack of " + in[0]); }
    if (Thread.holdsLock(lock)) bad("a lock kept after an overflow");
  }

  // ---- memory ----
  static void memory(Random r) {
    int seed = r.nextInt(), n = 2000 + r.nextInt(6000); Object[] first = null; WeakReference<Object> weak = null;
    for (int i = 0; i < n; i++) { Object[] next = { first, seed + i, (i & 15) == 0 ? new long[r.nextInt(200)] : null }; first = next; if (i == n / 2) weak = new WeakReference<>(next); }
    if (r.nextInt(400) == 0) System.gc();
    if (weak.get() == null) bad("a reference that was alive"); int i = n;
    for (Object[] at = first; at != null; at = (Object[]) at[0]) same("a list", (Integer) at[1], seed + --i); same("its length", i, 0);
  }

  // ---- java.util.concurrent, short threads, strings ----
  static final ConcurrentHashMap<Integer, Long> map = new ConcurrentHashMap<>(); static final LongAdder merged = new LongAdder();
  static void maps(Random r) { for (int i = 0; i < 300; i++) { int v = r.nextInt(100); map.merge(r.nextInt(500), (long) v, Long::sum); merged.add(v); } }
  static void threads(Random r) throws Exception { int seed = r.nextInt(); int[] got = new int[1]; Thread t = new Thread(() -> got[0] = work(new int[64], seed, 3000)); t.start(); t.join(); same("a short thread", got[0], work(new int[64], seed, 3000)); }
  static void strings(Random r) { StringBuilder b = new StringBuilder(); long sum = 0; for (int i = 0; i < 300; i++) { int v = r.nextInt(100000); sum += v; b.append(v).append(i % 7 == 0 ? ", " : ","); }
    long again = 0; for (String s : b.toString().split(", ?")) again += Integer.parseInt(s); same("numbers in a string", again, sum); }

  // ---- a class that is given other methods ----
  public static class Changes { static int one() { return 1; } static int many(int n) { int s = 0; for (int i = 0; i < n; i++) s += one(); return s; } }
  static Instrumentation agent; static volatile int phase;  // 0 before, 1 while, 2 after
  public static void premain(String a, Instrumentation i) { agent = i; }
  static void changed(Random r) { int before = phase, n = r.nextInt(3000), got = Changes.many(n), after = phase;
    if (before == 0 && after == 0) same("before the change", got, n); else if (before == 2) same("after the change", got, 100 * n); else if (got < n || got > 100 * n) bad("while it changes " + got); }
  static void change() throws Exception {
    byte[] b; try (InputStream in = Storm.class.getResourceAsStream("Storm$Changes.class")) { b = in.readAllBytes(); }
    ClassFile f = ClassFile.of();
    b = f.transformClass(f.parse(b), ClassTransform.transformingMethodBodies(m -> m.methodName().equalsString("one"), (x, e) -> { if (e instanceof java.lang.classfile.instruction.ConstantInstruction) x.bipush(100); else x.with(e); }));
    phase = 1; agent.redefineClasses(new ClassDefinition(Changes.class, b)); phase = 2;
  }

  public static void main(String[] a) throws Exception {
    int threads = Integer.parseInt(a[0]), seconds = Integer.parseInt(a[1]); long seed = Long.parseLong(a[2]);
    long begin = System.nanoTime(), end = begin + seconds * 1_000_000_000L;
    Thread[] all = new Thread[threads];
    for (int t = 0; t < threads; t++) { int me = t; (all[t] = new Thread(null, () -> {
      Random r = new Random(seed * 1000 + me);
      while (System.nanoTime() < end) { int what = r.nextInt(12); try { switch (what) {
        case 0, 1 -> classes(r); case 2 -> receivers(r); case 3 -> loops(r); case 4 -> locks(r); case 5 -> exceptions(r); case 6 -> { if (r.nextInt(8) == 0) overflow(r); }
        case 7 -> memory(r); case 8 -> maps(r); case 9 -> threads(r); case 10 -> strings(r); default -> changed(r);
      } done[what].increment(); } catch (Throwable e) { StringWriter w = new StringWriter(); e.printStackTrace(new PrintWriter(w)); bad("thrown in " + what + ": " + w); } }
    }, "storm " + t, 512 << 10)).start(); }
    if (agent != null) { Thread.sleep(seconds * 500L); change(); }
    for (Thread t : all) t.join();
    for (int i = 0; i < 16; i++) { same("a lock's count", one[i], held[i].sum()); same("a lock's other count", two[i], held[i].sum()); }
    long sum = 0; for (long v : map.values()) sum += v; same("a map's sum", sum, merged.sum());
    System.err.println("storm did " + Arrays.toString(done) + " in " + (System.nanoTime() - begin) / 1000000 + " ms, classes " + number.get());
    if (agent == null && a[3].equals("yes")) {
      File jar = new File("storm-agent.jar"); Manifest m = new Manifest(); m.getMainAttributes().putValue("Manifest-Version", "1.0"); m.getMainAttributes().putValue("Premain-Class", "Storm"); m.getMainAttributes().putValue("Can-Redefine-Classes", "true");
      new JarOutputStream(new FileOutputStream(jar), m).close();
      List<String> c = new ArrayList<>(List.of(System.getProperty("java.home") + "/bin/java", "-Xmn6m", "-javaagent:" + jar, "-cp", System.getProperty("java.class.path"))); c.addAll(System.getProperty("storm.options", "").isEmpty() ? List.of() : List.of(System.getProperty("storm.options").split(" ")));
      c.add("Storm"); c.addAll(List.of(a[0], a[1], a[2], "no")); Process p = new ProcessBuilder(c).redirectError(ProcessBuilder.Redirect.INHERIT).start();
      String out = new String(p.getInputStream().readAllBytes()); System.out.print("with a change: " + out); if (p.waitFor() != 0) System.out.println("exit " + p.exitValue());
    }
    System.out.println("wrong " + wrong.get());
  }
}
