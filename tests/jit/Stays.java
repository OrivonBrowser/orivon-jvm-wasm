// release: 27
// timeout: 240
// Code that is right and left at every call for the interpreter gives right answers, slowly: no other test would say so. Here another Java, with -XX:+PrintWasmJIT, runs each method
// many thousand times, where nothing is thrown and all is resolved, and what it prints must name each of them as compiled, and none as left or as calling a native that has code of its own.
// A Java that does not know the option prints nothing, and is held to the answers only.
import java.lang.invoke.*;
import java.lang.ref.*;
import java.util.*;
import java.util.function.*;
import java.util.regex.*;

public class Stays {
  static final int ROUNDS = 20000;
  interface Shape { int area(int k); default int twice(int k) { return area(k) * 2; } }
  interface Named { default int name(int k) { return k + 1; } }
  static class A implements Shape, Named, Cloneable { int n = 3; public int area(int k) { return n * k; } int over(int k) { return k; } int getN() { return n; } void setN(int k) { n = k; } void nothing() {} protected void finalize() { ended++; } static int ended; public A clone() { try { return (A) super.clone(); } catch (CloneNotSupportedException e) { throw new Error(e); } } }
  static class B extends A { public int area(int k) { return n + k; } int over(int k) { return k + 7; } int getN() { return n + 1; } void nothing() { n = 3; } protected void finalize() { ended += 2; } }
  static class C implements Shape { public int area(int k) { return k ^ 5; } }
  static class D implements Shape { public int area(int k) { return k | 5; } }
  static class E implements Shape { public int area(int k) { return k & 5; } }
  static class F extends E { public int area(int k) { return k - 5; } }
  static final class All { boolean z; byte b; char c; short s; int i; long j; float f; double d; Object o; volatile boolean vz; volatile byte vb; volatile char vc; volatile short vs; volatile int vi; volatile long vj; volatile float vf; volatile double vd; volatile Object vo; }
  static class Big { long a, b, c, d, e, f, g, h, i, j, k, l, m, n, o, p, q, r; int z; }

  static final A a = new A(); static final B b = new B(); static final All all = new All(); static final Object lock = new Object(); static final Shape[] five = { new A(), new B(), new C(), new D(), new E() };
  static final Object[] objects = new Object[16]; static final Shape[] shapes = new Shape[16]; static final A[] as = new A[16]; static final Runnable[] runs = new Runnable[16]; static final Runnable run = () -> {};
  static final int[] ints = new int[64]; static final long[] longs = new long[64]; static final float[] floats = new float[64]; static final double[] doubles = new double[64]; static final byte[] bytes = new byte[64]; static final boolean[] bools = new boolean[64];
  static final char[] chars = new char[64]; static final short[] shorts = new short[64]; static int si; static long sl; static volatile int svi; static Object so; static final Object[] kinds = { "a", 1, 2L, new int[1], new A(), new ArrayList<>() };
  static final MethodHandle HANDLE, VIRTUAL, FACE; static final VarHandle FIELD, ARRAY; static final WeakReference<Object> weak = new WeakReference<>(lock);
  static {
    try {
      MethodHandles.Lookup l = MethodHandles.lookup(); HANDLE = l.findStatic(Stays.class, "target", MethodType.methodType(int.class, int.class)); VIRTUAL = l.findVirtual(A.class, "over", MethodType.methodType(int.class, int.class));
      FACE = l.findVirtual(Shape.class, "area", MethodType.methodType(int.class, int.class)); FIELD = l.findVarHandle(All.class, "i", int.class); ARRAY = MethodHandles.arrayElementVarHandle(long[].class);
    } catch (ReflectiveOperationException e) { throw new Error(e); }
  }
  static int target(int i) { return i * 5; }

  static int divides(int i) { long l = i * 77777777777L; return i / (i % 7 + 1) + i % (i % 5 + 1) + (int) (l / (i % 9 + 1)) + (int) (l % (i % 3 + 1)) + i / 10 + i % 10 + (int) (l / -1) + i / -1; }
  static int floating(int i) { float f = i; double d = i; return (int) (f / 3 % 2.5f) + (int) (d / 3 % 2.5) + (f < 5 ? 1 : 0) + (d > 5 ? 1 : 0) + (int) Math.sqrt(d) + (int) Math.abs(-d) + (int) Math.floor(d / 7) + (int) Math.ceil(d / 7) + (int) Math.rint(d / 7) + (int) (long) d + (int) (long) f; }
  static int bits(int i) { return Integer.bitCount(i) + Long.bitCount(i * 7777777777L) + Integer.numberOfLeadingZeros(i) + Long.numberOfLeadingZeros(i) + Integer.numberOfTrailingZeros(i) + Long.numberOfTrailingZeros(i) + Float.floatToRawIntBits(i) + (int) Double.doubleToRawLongBits(i); }
  static int arrays(int i) {
    int k = i & 63; ints[k] = i; longs[k] = i; floats[k] = i; doubles[k] = i; bytes[k] = (byte) i; bools[k] = (i & 1) != 0; chars[k] = (char) i; shorts[k] = (short) i;
    return ints[k] + (int) longs[k] + (int) floats[k] + (int) doubles[k] + bytes[k] + (bools[k] ? 1 : 0) + chars[k] + shorts[k] + ints.length;
  }
  static int stores(int i) { int k = i & 15; objects[k] = a; objects[k] = null; objects[k] = "x"; shapes[k] = b; shapes[k] = five[i % 5]; as[k] = a; as[k] = b; runs[k] = run; return objects[k].hashCode() + shapes[k].area(i) + (as[k] == b ? 1 : 0) + (runs[k] == null ? 1 : 0); }
  static int fields(int i) {
    All x = all; x.z = i > 5; x.b = (byte) i; x.c = (char) i; x.s = (short) i; x.i = i; x.j = i; x.f = i; x.d = i; x.o = lock; x.vz = i > 5; x.vb = (byte) i; x.vc = (char) i; x.vs = (short) i; x.vi = i; x.vj = i; x.vf = i; x.vd = i; x.vo = lock;
    si += i; sl += i; svi = i; so = lock; return (x.z ? 1 : 0) + x.b + x.c + x.s + x.i + (int) x.j + (int) x.f + (int) x.d + (x.o == lock ? 1 : 0) + (x.vz ? 1 : 0) + x.vb + x.vc + x.vs + x.vi + (int) x.vj + (int) x.vf + (int) x.vd + (x.vo == lock ? 1 : 0) + si + (int) sl + svi;
  }
  static int casts(int i) {
    Object o = kinds[i % 6]; int r = o instanceof String ? 1 : 0; r += o instanceof Integer ? 2 : 0; r += o instanceof Number ? 4 : 0; r += o instanceof Shape ? 8 : 0; r += o instanceof int[] ? 16 : 0; r += o instanceof List ? 32 : 0; r += o instanceof AbstractList ? 64 : 0;
    r += o instanceof Object[] ? 128 : 0; Object p = five[i % 5]; r += ((Shape) p).area(i); Object q = i % 2 == 0 ? a : b; r += ((A) q).n; Object s = "str"; return r + ((String) s).length() + ((CharSequence) s).length() + ((Object[]) (Object) five).length;
  }
  static int calls(int i) { A x = i % 3 == 0 ? a : b; return x.over(i) + x.area(i) + x.name(i) + x.twice(i) + target(i) + five[i % 5].area(i) + five[i % 5].twice(i) + deep(i % 9) + x.hashCode() * 0; }
  static int deep(int n) { return n == 0 ? 0 : 1 + deep(n - 1); }
  static int allocates(int i) { Object o = new Object(); C x = new C(); Big g = new Big(); g.r = i; int[] n = new int[i % 40]; long[] l = new long[3]; Object[] p = new Object[2]; String[] q = new String[5]; byte[] y = new byte[i % 500]; return x.area(1) + g.z + (int) g.r + n.length + l.length + p.length + q.length + y.length + (o == p[0] ? 1 : 0); }
  static int many(int i) { return new int[2][3].length + new String[2][2][2][1].length; }
  static int locks(int i) { synchronized (lock) { synchronized (a) { return i + locked(i); } } }
  static synchronized int locked(int i) { return i * 3; }
  static int switches(int i) { int r = switch (i % 9) { case 0 -> 5; case 1 -> 6; case 2 -> 9; case 3 -> 1; case 4, 5 -> 8; default -> 0; }; return r + switch (i * 1000) { case 1000 -> 1; case 7000 -> 2; case 50000 -> 3; case 900000 -> 4; case -5 -> 9; case 123456 -> 12; default -> 0; }; }
  static int constants(int i) { Object o = String.class; Object s = "text"; return (o == null ? 1 : 0) + s.hashCode() + (int) 77777777777L + (int) 2.5e9 + 1234567 + (int) 7.5f; }
  static int adapters(int i) throws Throwable { IntSupplier s = () -> i + 4; Supplier<Object> t = () -> lock; return (int) HANDLE.invokeExact(i) + (int) VIRTUAL.invokeExact((A) b, i) + (int) FACE.invokeExact(five[i % 5], i) + s.getAsInt() + (t.get() == lock ? 1 : 0); }
  static int handles(int i) { FIELD.setVolatile(all, i); int r = (int) FIELD.getAndAdd(all, 3) + (FIELD.compareAndSet(all, i + 3, i) ? 1 : 0) + (int) FIELD.getAcquire(all); ARRAY.setRelease(longs, i & 63, (long) i); return r + (int) (long) ARRAY.getAndSet(longs, i & 63, 7L) + (int) (long) ARRAY.compareAndExchange(longs, i & 63, 7L, 9L); }
  static int natives(int i) {
    Object o = five[i % 5]; int r = System.identityHashCode(o) == o.hashCode() ? 1 : 0; r += o.getClass() == A.class ? 2 : 0; r += A.class.isInstance(o) ? 4 : 0; r += Shape.class.isAssignableFrom(o.getClass()) ? 8 : 0; r += B.class.getSuperclass() == A.class ? 16 : 0; r += weak.get() == lock ? 32 : 0; r += weak.refersTo(lock) ? 64 : 0;
    r += System.nanoTime() != 0 ? 128 : 0; r += System.currentTimeMillis() != 0 ? 256 : 0; r += plain.copy().n; r += ints.clone().length; r += Thread.currentThread() != null ? 512 : 0; System.arraycopy(ints, 0, ints, 1, i & 31); System.arraycopy(as, 0, objects, 0, 4); System.arraycopy(bytes, 3, bytes, 0, 61); return r;
  }
  static int text(int i) { String s = "n" + i + 'c' + (long) i; StringBuilder t = new StringBuilder(); t.append(i).append(s); return s.length() + t.length() + s.charAt(1) + s.indexOf('c'); }
  static int boxes(int i) { Integer x = i; Long y = (long) i; List<Integer> l = new ArrayList<>(); l.add(x); l.add(7); int r = 0; for (Integer z : l) r += z; Map<Integer, Integer> m = new HashMap<>(); m.put(x, 1); return r + y.intValue() + m.get(i); }
  static int loops(int i) { int r = 0; for (int k = 0; k < ints.length; k++) r += ints[k]; for (int k = 0; k < 8; k++) { for (int j = k; j < 8; j++) r ^= j * k; } long s = 0; int n = 5; while (n-- > 0) s += longs[n]; do { s++; } while (s < 0); return r + (int) s; }
  static int catches(int i) { int r = 0; try { r = ints[i & 63]; } catch (RuntimeException e) { r = 1; } finally { r++; } return r; }
  static class End { int n; End(int n) { this.n = n; } }
  /** What the interpreter has entries of its own for, and the first place of a table of methods. */
  static int accessors(int i) { a.setN(3); int r = 0; for (A x : new A[] { a, b }) { x.nothing(); r += x.getN(); x.setN(3); r = r * 5 + (x.equals(b) ? 1 : 0) + (x.toString() == null ? 1 : 0); } return r; }
  static int ends(int i) { A x = i % 2 == 0 ? a : b; int was = A.ended; x.finalize(); return A.ended - was; }
  static int locals(int i) {
    int a = i, b = a + 1, c = b + 1, d = c + 1, e = d + 1, f = e + 1, g = f + 1, h = g + 1; long j = h, k = j + 1, l = k + 1, m = l + 1; double n = m, o = n + 1, p = o + 1; float q = i, r = q + 1; End s = new End(i), t = s, u = t; a++; b += 1000; j -= 5; u = new End(2);
    return a + b + c + d + e + f + g + h + (int) (j + k + l + m) + (int) (n + o + p) + (int) (q + r) + s.n + t.n + u.n;
  }

  static final Plain plain = new Plain(); static class Plain implements Cloneable { int n = 3; Plain copy() { try { return (Plain) clone(); } catch (CloneNotSupportedException e) { throw new Error(e); } } }
  // The short form of every load and store, of each type.
  static int i4(int a, int b, int c, int d) { a += d; b += a; c += b; d += c; return a ^ b ^ c ^ d; }
  static long l2(long a, long b) { a += b; b += a; return a ^ b; }
  static long l3(int x, long a, long b) { a += b; b += a; return a ^ b + x; }
  static float f4(float a, float b, float c, float d) { a += d; b += a; c += b; d += c; return a + b + c + d; }
  static double d2(double a, double b) { a += b; b += a; return a + b; }
  static double d3(int x, double a, double b) { a += b; b += a; return a + b + x; }
  static int a4(int[] a, int[] b, int[] c, int[] d) { int[] t = a; a = d; b = t; c = b; d = c; return a[0] + b[0] + c[0] + d[0]; }
  static int slots(int i) { return i4(i, 2, 3, 4) + (int) l2(i, 5) + (int) l3(i, 6, 7) + (int) f4(i, 1, 2, 3) + (int) d2(i, 3) + (int) d3(i, 4, 5) + a4(ints, ints, ints, ints); }
  /** What code was made for the first way alone, and then goes the other one for good: it is made again. The caller is a loop, and here code that calls code. */
  static class Late { static int n = 4; int m = n; static int get(int i) { return i + n; } }
  static int second(int i) { return i < 3000 ? i * 5 + (i ^ 3) - (i >> 2) + (i << 3) : Late.get(i) + new Late().m + Late.n; }
  static int second(int i, int k) { int r = i; for (int j = 0; j < 3; j++) r = r * 31 + (i < 3000 ? j : Late.n * k) + (r >>> 7); return r; }
  static int later(int i) { return second(i) + second(i, 2); }
  interface Case { int ask(int i) throws Throwable; }
  static final Map<String, Case> CASES = new LinkedHashMap<>();
  static {
    CASES.put("divides", Stays::divides); CASES.put("floating", Stays::floating); CASES.put("bits", Stays::bits); CASES.put("arrays", Stays::arrays); CASES.put("stores", Stays::stores); CASES.put("fields", Stays::fields); CASES.put("casts", Stays::casts); CASES.put("calls", Stays::calls);
    CASES.put("allocates", Stays::allocates); CASES.put("many", Stays::many); CASES.put("locks", Stays::locks); CASES.put("switches", Stays::switches); CASES.put("constants", Stays::constants); CASES.put("adapters", Stays::adapters); CASES.put("handles", Stays::handles);
    CASES.put("natives", Stays::natives); CASES.put("text", Stays::text); CASES.put("boxes", Stays::boxes); CASES.put("loops", Stays::loops); CASES.put("catches", Stays::catches); CASES.put("locals", Stays::locals); CASES.put("accessors", Stays::accessors); CASES.put("ends", Stays::ends); CASES.put("slots", Stays::slots); CASES.put("later", Stays::later);
  }
  static int rounds(Case c) throws Throwable { int r = 0; for (int i = 0; i < ROUNDS; i++) r = r * 31 + c.ask(i); return r; }

  static final Pattern MADE = Pattern.compile("wasm jit: \\S+ Stays\\.(\\w+)\\(.*@0, \\d+ bytecodes, \\d+ bytes.*"), SLOW = Pattern.compile("wasm jit: (\\d+) times (.*)");
  public static void main(String[] args) throws Throwable {
    if (args.length > 0) { for (var e : CASES.entrySet()) if (args[0].equals("all") || List.of(args).contains(e.getKey())) { int r = rounds(e.getValue()); System.out.println(e.getKey() + " " + (e.getKey().equals("stores") ? "done" : r)); } return; }
    // What the compiler gives up of the programs beside this one, which hold every form there is, and why. Loops with two ways in and the JDK's own two huge methods are known.
    for (String other : new String[] { "Forms", "JitCheck" }) {
      Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-XX:+IgnoreUnrecognizedVMOptions", "-XX:+PrintWasmJIT", "-XX:WasmJITCallThreshold=1", "-XX:WasmJITLoopThreshold=1", "-Xmx300m", "-cp", System.getProperty("java.class.path"), other).redirectErrorStream(true).start();
      Pattern gives = Pattern.compile("wasm jit: (.*) @(\\d+), \\d+ bytecodes, (\\D.*?) ?0 bytes,.*"); int all = 0; Set<String> up = new TreeSet<>();
      for (String l : new String(p.getInputStream().readAllBytes()).split("\n")) { Matcher m = gives.matcher(l); if (m.find()) { if (!l.contains("into_a_loop") && !l.matches(".*SystemModules.*too large.*")) up.add(m.group(3) + ": " + m.group(1)); } else if (l.contains("bytecodes, ")) all++; }
      System.out.println(other + " " + p.waitFor()); if (System.getProperty("java.vm.name").contains("Zero")) { if (all < 500) System.out.println("only " + all + " made"); up.forEach(System.out::println); }
    }
    for (String options : new String[] { "", "-XX:-WasmJITInline", "-XX:+UseParallelGC", "-XX:+UseG1GC" }) {
      List<String> which = options.contains("GC") ? List.of("arrays", "stores", "fields", "calls", "loops") : List.of("all");
      List<String> c = new ArrayList<>(List.of(System.getProperty("java.home") + "/bin/java", "-XX:+IgnoreUnrecognizedVMOptions", "-XX:+PrintWasmJIT", "-Xmx200m")); if (!options.isEmpty()) c.add(options); c.addAll(List.of("-cp", System.getProperty("java.class.path"), "Stays")); c.addAll(which);
      // Which methods get code of their own is asked of the thresholds as they are, not of those this run was given for every Java.
      ProcessBuilder asked = new ProcessBuilder(c).redirectErrorStream(true); asked.environment().remove("JDK_JAVA_OPTIONS"); Process p = asked.start(); Set<String> made = new HashSet<>(); Map<String, Integer> slow = new TreeMap<>(); boolean tells = false;
      for (String l : new String(p.getInputStream().readAllBytes()).split("\n")) {
        Matcher m = MADE.matcher(l), s = SLOW.matcher(l); int at = l.indexOf("wasm jit: "); tells |= at >= 0;
        if (m.find()) made.add(m.group(1)); else if (s.find()) slow.merge(s.group(2), Integer.parseInt(s.group(1)), Math::max); else if (at < 0 && !l.startsWith("NOTE") && !l.contains("warning")) System.out.println(l);
      }
      System.out.println("[" + options + "] " + p.waitFor());
      // Where small methods go into who calls them these four are never called, and so no code of their own.
      if (tells || which.size() > 1 && System.getProperty("java.vm.name").contains("Zero")) for (String n : which.size() > 1 ? which : CASES.keySet()) if (options.isEmpty() && Set.of("divides", "bits", "constants", "catches").contains(n) ? made.contains(n) : !made.contains(n)) System.out.println((made.contains(n) ? "not in its caller: " : "not compiled: ") + n);
      // The first times are the interpreter's, and one of some hundred objects finds its thread's memory used up.
      for (var e : slow.entrySet()) if (e.getValue() >= ROUNDS / 4) System.out.println(e.getValue() + " times " + e.getKey());
    }
  }
}
