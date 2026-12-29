// release: 27
// timeout: 180
// vm: -Xmx512m -XX:+IgnoreUnrecognizedVMOptions -XX:+UseCountedLoopSafepoints -XX:LoopStripMiningIter=1000
// Threads in every kind of loop, while another asks for stack traces, a collection and the redefinition of a class: all have to stand soon, and
// a trace has to name what runs. `Safepoints 10000` asks for so many traces of all of them at the end (1,000 without). Times go to standard error.
import java.io.*;
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.instrument.*;
import java.lang.invoke.*;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;
import java.util.jar.*;
import java.util.zip.*;
import static java.lang.constant.ConstantDescs.*;

public class Safepoints {
  static boolean over; static volatile boolean stop; static volatile long sink; static int plain;
  static final byte[] A = new byte[60 << 20], B = new byte[60 << 20];
  interface Loop { void run() throws Throwable; }
  static final Map<String, Loop> loops = new LinkedHashMap<>();
  static void empty() { for (;;) { } }
  static void counted() { while (!stop) for (int i = 0; i < Integer.MAX_VALUE; i++) { } }
  static void countedBody() { while (!stop) { int s = 0; for (int i = 0; i < 2_000_000_000; i++) s += i ^ (s >> 3); sink = s; } }
  static void down() { while (!stop) { long s = 0; for (long i = 1L << 28; i > 0; i--) s ^= i; sink = s; } }
  static void plainField() { while (!over) { } }
  static void nested() { while (!stop) { int s = 0; for (int i = 0; i < 20000; i++) for (int j = 0; j < 20000; j++) s += i * j; sink = s; } }
  static void doWhile() { int x = 1; do { x = x * 31 + 7; if (x == 12) x++; } while (!stop); }
  static int f(int n) { return n < 2 ? n : f(n - 1) + f(n - 2); }
  static void recursive() { while (!stop) sink = f(32); }
  static void array() { int[] a = new int[1 << 20]; while (!stop) for (int i = 0; i < a.length; i++) a[i] += i; }
  static void exceptions() { int n = 0; while (!stop) try { if (n++ >= 0 | n < 0) throw new IllegalStateException(); } catch (IllegalStateException e) { plain++; } }
  static void switches() { int s = 0; while (!stop) for (int i = 0; i < 100_000_000; i++) switch (s & 7) { case 0 -> s += 3; case 1 -> s ^= 9; case 2 -> s += i; case 5 -> s--; default -> s += 5; } }
  static void allocates() { Object[] keep = new Object[100]; int i = 0; while (!stop) keep[i++ % 100] = new int[i & 63]; sink = keep.length; }
  static void locks() { Object o = new Object(); while (!stop) synchronized (o) { plain++; } }
  static void copies() { while (!stop) { System.arraycopy(A, 0, B, 0, A.length); System.arraycopy(B, 0, B, 1, B.length - 1); } }
  static void fills() { while (!stop) Arrays.fill(B, (byte) 3); }
  static void natives() { while (!stop) { CRC32 c = new CRC32(); c.update(A, 0, A.length); sink = c.getValue(); } }
  static void deflates() { while (!stop) { Deflater d = new Deflater(1); d.setInput(A, 0, 8 << 20); d.finish(); byte[] o = new byte[1 << 16]; while (!d.finished()) d.deflate(o); d.end(); } }
  static void big() { BigInteger x = BigInteger.ONE.shiftLeft(200_000).subtract(BigInteger.TEN); while (!stop) sink = x.multiply(x).bitLength(); }
  static void handles() throws Throwable { MethodHandle h = MethodHandles.lookup().findStatic(Safepoints.class, "f", MethodType.methodType(int.class, int.class)); while (!stop) sink = (int) h.invokeExact(5); }
  static void straight() throws Throwable { MethodHandle h = body(); while (!stop) sink = (int) h.invokeExact(5); }
  static void sleeps() { while (!stop) try { Thread.sleep(1); } catch (InterruptedException e) { } }
  static void parks() { while (!stop) LockSupport.parkNanos(100_000); }
  static void waits() throws Throwable { Object o = new Object(); while (!stop) synchronized (o) { o.wait(1); } }
  static void yields() { while (!stop) Thread.yield(); }
  static void spins() { while (!stop) Thread.onSpinWait(); }
  static void sorts() { int[] a = new Random(1).ints(300_000).toArray(); while (!stop) { int[] b = a.clone(); Arrays.sort(b); sink = b[0]; } }
  static void strings() { while (!stop) { StringBuilder b = new StringBuilder(); for (int i = 0; i < 1000; i++) b.append(i).append(','); sink = b.toString().split(",").length; } }

  /** 6,000 bytes of arithmetic without a branch. */
  static MethodHandle made;
  static synchronized MethodHandle body() throws Throwable {
    if (made != null) return made;
    byte[] b = ClassFile.of().build(ClassDesc.of("Safepoints$Straight"), c -> c.withMethodBody("straight", MethodTypeDesc.of(CD_int, CD_int), ClassFile.ACC_STATIC | ClassFile.ACC_PUBLIC, x -> { x.iload(0); for (int i = 0; i < 1000; i++) x.bipush(i % 100 + 1).imul().iload(0).ixor(); x.ireturn(); }));
    return made = MethodHandles.lookup().findStatic(MethodHandles.lookup().defineClass(b), "straight", MethodType.methodType(int.class, int.class));
  }
  static {
    loops.put("counted", Safepoints::counted); loops.put("countedBody", Safepoints::countedBody); loops.put("down", Safepoints::down); loops.put("nested", Safepoints::nested); loops.put("doWhile", Safepoints::doWhile);
    loops.put("recursive", Safepoints::recursive); loops.put("array", Safepoints::array); loops.put("exceptions", Safepoints::exceptions); loops.put("switches", Safepoints::switches); loops.put("allocates", Safepoints::allocates); loops.put("locks", Safepoints::locks);
    loops.put("copies", Safepoints::copies); loops.put("fills", Safepoints::fills); loops.put("natives", Safepoints::natives); loops.put("deflates", Safepoints::deflates); loops.put("big", Safepoints::big); loops.put("handles", Safepoints::handles); loops.put("straight", Safepoints::straight);
    loops.put("sleeps", Safepoints::sleeps); loops.put("parks", Safepoints::parks); loops.put("waits", Safepoints::waits); loops.put("yields", Safepoints::yields); loops.put("spins", Safepoints::spins); loops.put("sorts", Safepoints::sorts); loops.put("strings", Safepoints::strings); loops.put("plainField", Safepoints::plainField); loops.put("empty", Safepoints::empty);
  }
  static Thread start(String name, Loop l) { Thread t = new Thread(() -> { try { l.run(); } catch (Throwable e) { System.out.println(name + " " + e); } }, name); t.setDaemon(true); t.start(); return t; }
  static long worst; static String worstOf = "";
  static void timed(String what, Loop l) throws Throwable { long b = System.nanoTime(); l.run(); long ms = (System.nanoTime() - b) / 1_000_000; if (ms > worst) { worst = ms; worstOf = what; } }

  static int nonsense;
  static void look(Map<Thread, StackTraceElement[]> all, Collection<String> names) {
    int found = 0;
    for (var e : all.entrySet()) { String n = e.getKey().getName(); if (!names.contains(n)) continue; found++; StackTraceElement[] s = e.getValue();
      if (s.length == 0) { if (e.getKey().isAlive()) bad(n + " has no frames"); continue; }
      boolean mine = false; for (StackTraceElement f : s) { if (f.getMethodName().equals(n)) mine = true; if (f.getClassName().equals("Safepoints") && (f.getLineNumber() < 20 || f.getLineNumber() > 140)) bad(n + " in line " + f); if (f.getLineNumber() == 0 || f.getLineNumber() < -2) bad(n + " " + f); }
      if (!mine) bad(n + " is in " + Arrays.toString(s));
      if (!s[s.length - 1].getMethodName().equals("run") || !s[s.length - 1].getClassName().equals("java.lang.Thread")) bad(n + " began in " + s[s.length - 1]); }
    if (found != names.size()) bad("saw " + found + " of " + names.size());
  }
  /** Each thread is in its loop: on a busy machine one is alive for a while before it has a frame. */
  static void began(Collection<String> names) throws InterruptedException {
    for (var e : Thread.getAllStackTraces().keySet()) if (names.contains(e.getName())) while (Arrays.stream(e.getStackTrace()).noneMatch(f -> f.getMethodName().equals(e.getName()))) Thread.sleep(10); }
  static void bad(String s) { if (nonsense++ < 5) System.out.println("nonsense: " + s); }

  static Instrumentation agent; public static void premain(String a, Instrumentation i) { agent = i; }
  public static class Changed { public static int value() { return 1; } }

  public static void main(String[] args) throws Throwable {
    if (args.length > 0 && args[0].equals("agent")) { redefine(); return; }
    int traces = args.length > 0 ? Integer.parseInt(args[0]) : 1000;
    for (var l : loops.entrySet()) {
      if (l.getKey().equals("empty")) continue;  // it never ends: last
      stop = over = false; worst = 0; Thread t = start(l.getKey(), l.getValue()); Thread u = start(l.getKey(), l.getValue()); Thread.sleep(300);
      for (int i = 0; i < 10; i++) { timed("traces", () -> look(Thread.getAllStackTraces(), List.of())); timed("one trace", () -> t.getStackTrace()); if (i % 5 == 0) timed("collection", System::gc); }
      stop = over = true; if (!l.getKey().equals("plainField")) /* a compiler may read it once */ { t.join(60_000); u.join(60_000); if (t.isAlive() || u.isAlive()) System.out.println(l.getKey() + " does not end " + Arrays.toString(t.getStackTrace())); }
      System.err.println(l.getKey() + " " + worst + " ms (" + worstOf + ")"); System.out.println(l.getKey() + (worst < 5000 ? " stood" : " took " + worst + " ms"));
    }
    stop = over = false; List<String> names = new ArrayList<>(); for (String n : List.of("empty", "recursive", "array", "exceptions", "allocates", "locks", "handles", "strings", "sorts")) { names.add(n); start(n, loops.get(n)); }
    began(names); worst = 0; long b = System.nanoTime();
    for (int i = 0; i < traces; i++) timed("traces", () -> look(Thread.getAllStackTraces(), names));
    System.err.println("a trace of all " + (System.nanoTime() - b) / 1000 / traces + " us, worst " + worst); System.out.println("nonsense " + nonsense); stop = over = true;

    Manifest m = new Manifest(); java.util.jar.Attributes a = m.getMainAttributes(); a.putValue("Manifest-Version", "1.0"); a.putValue("Premain-Class", "Safepoints"); a.putValue("Can-Redefine-Classes", "true");
    try (JarOutputStream j = new JarOutputStream(new FileOutputStream("agent.jar"), m)) { }
    Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-Xmx300m", "-javaagent:agent.jar", "-cp", System.getProperty("java.class.path"), "Safepoints", "agent").redirectError(ProcessBuilder.Redirect.INHERIT).start();
    for (String l : new String(p.getInputStream().readAllBytes()).split("\n")) if (!l.startsWith("NOTE")) System.out.println(l);
    System.out.println("ended with " + p.waitFor()); System.exit(0);
  }
  static void redefine() throws Throwable {
    List<String> names = new ArrayList<>(); for (String n : List.of("empty", "counted", "nested", "recursive", "exceptions", "locks", "handles", "straight", "strings", "waits", "big")) { names.add(n); start(n, loops.get(n)); }
    began(names); Thread.sleep(1500); byte[] old; try (InputStream in = Safepoints.class.getResourceAsStream("Safepoints$Changed.class")) { old = in.readAllBytes(); }
    ClassFile f = ClassFile.of(); String s = "";
    for (int i = 0; i < 4; i++) { int k = i; byte[] b = f.transformClass(f.parse(old), ClassTransform.transformingMethodBodies((x, e) -> { if (e instanceof java.lang.classfile.instruction.ConstantInstruction c) x.bipush(10 + k); else x.with(e); }));
      timed("redefinition " + i, () -> agent.redefineClasses(new ClassDefinition(Changed.class, b))); s += " " + Changed.value(); for (int j = 0; j < 20; j++) look(Thread.getAllStackTraces(), names); }
    System.err.println("redefined, worst " + worst + " ms (" + worstOf + ")"); System.out.println("redefined" + s + (worst < 5000 ? " soon" : " after " + worst + " ms") + " nonsense " + nonsense);
    Runtime.getRuntime().halt(0);
  }
}
