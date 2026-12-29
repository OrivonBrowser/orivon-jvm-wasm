// release: 27
// timeout: 120
// vm: -Xmn2m --add-exports java.base/jdk.internal.misc=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED
// What compiled code answers by itself where a method is native or an intrinsic: every access of Unsafe, on an object, an array and plain memory, as a copy in a small
// caller and as a call; Math's and the wrappers' bits; and natives that need no frame, for the arguments they answer and those that they leave to the VM.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.lang.ref.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.*;
import static java.lang.constant.ConstantDescs.*;

public class Answers {
  static final ClassDesc UNSAFE = ClassDesc.of("jdk.internal.misc.Unsafe"), SELF = ClassDesc.of("Accesses"), HOST = ClassDesc.of("Answers");
  static final int STATIC = ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC;




  static ClassDesc desc(Class<?> c) { return ClassDesc.ofDescriptor(c.descriptorString()); }
  static boolean wanted(Method m) {
    if (!Modifier.isPublic(m.getModifiers()) || Modifier.isStatic(m.getModifiers())) return false;
    String n = m.getName(); Class<?>[] p = m.getParameterTypes();
    if (!n.matches("(get|put|compareAnd|weakCompareAnd).*") || n.contains("Address") || n.contains("Uncompressed") || p.length < 2 || p[0] != Object.class || p[1] != long.class) return false;
    for (int i = 2; i < p.length; i++) if (!p[i].isPrimitive() && p[i] != Object.class) return false;
    return true;
  }
  static String name(Method m) { StringBuilder b = new StringBuilder(m.getName()); for (Class<?> c : m.getParameterTypes()) b.append('_').append(c.getSimpleName()); return b.toString(); }
  /** The class of an access's value. */
  static Class<?> kind(Method m) {
    Class<?>[] p = m.getParameterTypes(); if (p.length > 2 && p[2] != boolean.class) return p[2];
    if (m.getName().contains("Boolean")) return boolean.class; return p.length > 2 && !m.getName().startsWith("get") ? p[2] : m.getReturnType();
  }

  /** static R name(Unsafe u, Object o, long at, T... values), for each. */
  static byte[] make(List<Method> all) {
    return ClassFile.of().build(SELF, b -> { for (Method m : all) for (boolean called : new boolean[] { false, true }) {
      List<ClassDesc> own = new ArrayList<>(); for (Class<?> c : m.getParameterTypes()) own.add(desc(c));
      MethodTypeDesc type = MethodTypeDesc.of(desc(m.getReturnType()), own); own.add(0, UNSAFE);
      b.withMethodBody((called ? "called_" : "") + name(m), MethodTypeDesc.of(desc(m.getReturnType()), own), STATIC, x -> {
        if (called) for (int i = 0; i < 80; i++) x.nop();
        int slot = 0; for (ClassDesc d : own) { TypeKind k = TypeKind.from(d); x.loadLocal(k, slot); slot += k.slotSize(); }
        x.invokevirtual(UNSAFE, m.getName(), type).return_(TypeKind.from(desc(m.getReturnType()))); }); }
      b.withMethodBody("fences", MethodTypeDesc.of(CD_int, UNSAFE, CD_int), STATIC, x -> { for (String f : new String[] { "loadFence", "storeFence", "fullFence", "storeStoreFence", "loadLoadFence" }) x.aload(0).invokevirtual(UNSAFE, f, MTD_void); x.iload(1).iconst_1().iadd().ireturn(); });
      b.withMethodBody("allocate", MethodTypeDesc.of(CD_Object, UNSAFE, CD_Class), STATIC, x -> x.aload(0).aload(1).invokevirtual(UNSAFE, "allocateInstance", MethodTypeDesc.of(CD_Object, CD_Class)).areturn());
      // Loops of its own, so that the handles do not come between.
      for (Method m : all) for (boolean called : new boolean[] { false, true }) loop(b, m, called);
    });
  }
  /** static long all_name(Unsafe u, Object o, long at, int n, Object p, Object q): n times, each with other values; what it gave and what was there after. */
  static void loop(ClassBuilder b, Method m, boolean called) {
    List<ClassDesc> own = new ArrayList<>(List.of(UNSAFE)); for (Class<?> c : m.getParameterTypes()) own.add(desc(c));
    Class<?>[] p = m.getParameterTypes(); Class<?> kind = kind(m); String K = kind == Object.class ? "Reference" : kind.getSimpleName().substring(0, 1).toUpperCase() + kind.getSimpleName().substring(1);
    b.withMethodBody((called ? "all_called_" : "all_") + name(m), MethodTypeDesc.of(CD_long, UNSAFE, CD_Object, CD_long, CD_int, CD_Object, CD_Object), STATIC, x -> {
      Label top = x.newLabel(); int sum = 7; x.lconst_0().lstore(sum).labelBinding(top).aload(0).aload(1).lload(2);
      for (int i = 2; i < p.length; i++) {
        if (p[i] == boolean.class && kind != boolean.class) x.iload(4).iconst_1().iand();
        // What is expected is there every other time.
        else if (i == 2 && p.length == 4 && m.getName().contains("ompare")) { Label no = x.newLabel(), e = x.newLabel(); x.iload(4).iconst_1().iand().ifeq(no).aload(0).aload(1).lload(2).invokevirtual(UNSAFE, "get" + K, MethodTypeDesc.of(desc(kind), CD_Object, CD_long)).goto_(e).labelBinding(no); value(x, kind, 3); x.labelBinding(e); }
        else value(x, p[i], i);
      }
      x.invokestatic(SELF, (called ? "called_" : "") + name(m), MethodTypeDesc.of(desc(m.getReturnType()), own)); if (m.getReturnType() != void.class) take(x, m.getReturnType(), sum);
      x.aload(0).aload(1).lload(2).invokevirtual(UNSAFE, "get" + K, MethodTypeDesc.of(desc(kind), CD_Object, CD_long)); take(x, kind, sum);
      x.iinc(4, -1).iload(4).ifgt(top).lload(sum).lreturn(); });
  }
  static void value(CodeBuilder x, Class<?> c, int n) {
    if (c == Object.class) { Label a = x.newLabel(), e = x.newLabel(); x.iload(4).iconst_2().iand().ifeq(a).aload(5).goto_(e).labelBinding(a).aload(6).labelBinding(e); return; }
    x.iload(4).loadConstant(0x1234567 * n).imul();
    if (c == long.class) x.i2l().loadConstant(0x700000001L).lmul(); else if (c == double.class) x.i2d().loadConstant(.37).dmul(); else if (c == float.class) x.i2f();
    else if (c == boolean.class) x.iconst_1().iand(); else if (c == byte.class) x.i2b(); else if (c == char.class) x.i2c(); else if (c == short.class) x.i2s();
  }
  static void take(CodeBuilder x, Class<?> c, int sum) {
    if (c == Object.class) x.invokestatic(HOST, "hash", MethodTypeDesc.of(CD_int, CD_Object)).i2l(); else if (c == double.class) x.invokestatic(CD_Double, "doubleToRawLongBits", MethodTypeDesc.of(CD_long, CD_double));
    else if (c == float.class) x.invokestatic(CD_Float, "floatToRawIntBits", MethodTypeDesc.of(CD_int, CD_float)).i2l(); else if (c != long.class) x.i2l();
    x.lload(sum).loadConstant(31L).lmul().ladd().lstore(sum);
  }
  public static int hash(Object o) { return o == null ? 3 : o.hashCode(); }

  static long call(MethodHandle h, Object... a) throws Throwable { return (long) h.invokeWithArguments(a); }
  static void accesses() throws Throwable {
    Class<?> unsafe = Class.forName("jdk.internal.misc.Unsafe"); Object u = unsafe.getMethod("getUnsafe").invoke(null);
    List<Method> all = new ArrayList<>(); for (Method m : unsafe.getMethods()) if (wanted(m)) all.add(m); all.sort(Comparator.comparing(Answers::name));
    MethodHandles.Lookup here = MethodHandles.lookup(); Class<?> made = here.defineClass(make(all));
    long bytes = ((Number) unsafe.getField("ARRAY_BYTE_BASE_OFFSET").get(null)).longValue(), objects = ((Number) unsafe.getField("ARRAY_OBJECT_BASE_OFFSET").get(null)).longValue();
    long memory = (long) unsafe.getMethod("allocateMemory", long.class).invoke(u, 64L); unsafe.getMethod("setMemory", long.class, long.class, byte.class).invoke(u, memory, 64L, (byte) 0);
    for (Method m : all) {
      StringBuilder line = new StringBuilder(name(m)); Class<?> k = kind(m); long before = -1;
      for (String how : new String[] { "all_", "all_called_" }) {
        MethodHandle h = here.findStatic(made, how + name(m), MethodType.methodType(long.class, unsafe, Object.class, long.class, int.class, Object.class, Object.class)); long r = 0;
        Object[] array = new Object[8]; byte[] raw = new byte[48]; int from = (int) (24 - bytes); for (int i = 0; i < 24; i++) raw[from + i] = (byte) (i * 0x47 + 1); if (k == boolean.class) raw[from] = 1;  // at a multiple of 8
        for (int i = 0; i < 6; i++) r = r * 31 + (k == Object.class ? call(h, u, array, objects + 4 * (long) ((Number) unsafe.getField("ARRAY_OBJECT_INDEX_SCALE").get(null)).intValue(), 200, "p" + i, i == 3 ? null : "q" + i)
          : call(h, u, raw, 24 + (m.getName().endsWith("Unaligned") ? i : 0), 200, null, null));
        if (k != Object.class) { unsafe.getMethod("putLong", Object.class, long.class, long.class).invoke(u, null, memory + 8, 1L); for (int i = 0; i < 3; i++) r = r * 31 + call(h, u, null, memory + 8, 200, null, null); }
        r = r * 31 + Arrays.hashCode(Arrays.copyOfRange(raw, from, from + 24)) + Arrays.hashCode(array); if (before != r) line.append(' ').append(Long.toHexString(r)); before = r;
      }
      System.out.println(line);
    }
    unsafe.getMethod("freeMemory", long.class).invoke(u, memory);
    MethodHandle fences = here.findStatic(made, "fences", MethodType.methodType(int.class, unsafe, int.class)); int n = 0; for (int i = 0; i < 1000; i++) n = (int) fences.invoke(u, n); System.out.println("fences " + n);
    MethodHandle allocate = here.findStatic(made, "allocate", MethodType.methodType(Object.class, unsafe, Class.class));
    for (Class<?> c : new Class<?>[] { Plain.class, Large.class, Kept.class, Abstract.class, Face.class, int[].class, int.class, Never.class }) {
      Map<String, Integer> said = new TreeMap<>(); for (int i = 0; i < 400; i++) { String s; try { Object o = allocate.invoke(u, c); s = o.getClass().getName() + (o instanceof Plain p ? " " + p.a + p.b : o instanceof Large l ? " " + l.a + l.z : ""); } catch (Throwable t) { s = t.getClass().getName(); } said.merge(s, 1, Integer::sum); }
      System.out.println("allocate " + c + " " + said);
    }
  }
  static class Plain { int a = 5; String b = "b"; }
  static class Large { long a = 1, b, c, d, e, f, g, h, i, j, k, l, m, n, o, p, q, r, s, t; Object z = "z"; Large() { } }
  static class Kept { static int made; int a; @SuppressWarnings("removal") protected void finalize() { made++; } }
  static abstract class Abstract { int a; }
  interface Face { }
  static class Never { static { if (true) throw new IllegalStateException("never"); } }

  // ---- bits ----
  static long bits(int i, long l, float f, double d) {
    long r = Integer.bitCount(i) + 100 * Integer.numberOfLeadingZeros(i) + 10000 * Integer.numberOfTrailingZeros(i) + 1000000L * Long.bitCount(l) + 100000000L * Long.numberOfLeadingZeros(l) + 10000000000L * Long.numberOfTrailingZeros(l);
    r = r * 31 + Float.floatToRawIntBits(Math.abs(f)); r = r * 31 + Double.doubleToRawLongBits(Math.abs(d)); r = r * 31 + Double.doubleToRawLongBits(Math.floor(d)); r = r * 31 + Double.doubleToRawLongBits(Math.ceil(d));
    r = r * 31 + Double.doubleToRawLongBits(Math.rint(d)); r = r * 31 + Double.doubleToRawLongBits(Math.sqrt(Math.abs(d))); r = r * 31 + Double.doubleToRawLongBits(StrictMath.sqrt(Math.abs(f)));
    return r * 31 + Math.max(i, 5) + Math.min(l, 7) + Math.round(f) + Math.round(d) + Integer.reverseBytes(i) + Long.reverse(l);
  }
  static void numbers() {
    int[] is = { 0, 1, -1, 255, Integer.MIN_VALUE, Integer.MAX_VALUE, 0x10000, 0x00f0f000 }; long[] ls = { 0, 1, -1, 1L << 40, Long.MIN_VALUE, Long.MAX_VALUE, 0xff00000000L };
    double[] ds = { 0.0, -0.0, .5, -.5, 1.5, 2.5, -2.5, 1e18, -1e300, Double.MIN_VALUE, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN, 0.49999999999999994, 4503599627370497.5 };
    long r = 0; for (int k = 0; k < 6; k++) for (int i : is) for (long l : ls) for (double d : ds) r = r * 31 + bits(i, l, (float) d, d); System.out.println("bits " + Long.toHexString(r));
  }

  // ---- natives ----
  static class Copied implements Cloneable { int a; Object b; long[] c = { 1, 2 }; Copied(int a) { this.a = a; b = "b" + a; } Copied copy() throws CloneNotSupportedException { return (Copied) super.clone(); } }
  static class Finalized extends Copied { Finalized() { super(9); } @SuppressWarnings("removal") protected void finalize() { } }
  static class NotCopied { Object copy() throws CloneNotSupportedException { return super.clone(); } }
  static class Soft extends SoftReference<Object> implements Cloneable { Soft(Object o) { super(o); } }
  static int identity(Object o) { return System.identityHashCode(o); }
  static int own(Object o) { return o.hashCode(); }
  static Object get(Reference<?> r) { return r.get(); }
  static boolean refers(Reference<Object> r, Object o) { return r.refersTo(o); }
  static boolean instance(Class<?> c, Object o) { return c.isInstance(o); }
  static boolean assignable(Class<?> c, Class<?> d) { return c.isAssignableFrom(d); }
  static Class<?> above(Class<?> c) { return c.getSuperclass(); }
  static long nanos() { return System.nanoTime(); }
  static long millis() { return System.currentTimeMillis(); }
  static Class<?> of(Object o) { return o.getClass(); }
  static Object[] objects(Object[] a) { return a.clone(); }
  static int[] ints(int[] a) { return a.clone(); }
  static long[] longs(long[] a) { return a.clone(); }
  static byte[] bytes(byte[] a) { return a.clone(); }
  /** What each of these gives, or throws, in 500 rounds: the last ones are compiled, and all have to be the same. */
  interface Asked { Object ask() throws Throwable; }
  static void same(String what, Asked f) {
    String first = null;
    for (int i = 0; i < 500; i++) { String s; try { s = String.valueOf(f.ask()); } catch (Throwable t) { s = t.getClass().getName(); } if (first == null) first = s; else if (!s.equals(first)) { System.out.println(what + " round " + i + ": " + s + ", at first " + first); return; } }
    System.out.println(what + " " + first);
  }
  static void natives() throws Throwable {
    Object o = new Object(), locked = new Object(), a = "a"; int h = identity(o); own(locked); int l = identity(locked);
    same("identity", () -> identity(o) == h && own(o) == h); same("identity of null", () -> identity(null)); same("hash of null", () -> own(null)); same("a new one's", () -> { Object n = new Object(); int x = identity(n); return x == identity(n) && x == own(n) && x != 0; });
    Thread t = new Thread(() -> { synchronized (locked) { try { locked.wait(300); } catch (InterruptedException e) { } } }); t.start(); same("a locked one's", () -> { synchronized (locked) { return identity(locked) == l; } }); t.join();
    Reference<Object> weak = new WeakReference<>(a), soft = new SoftReference<>(a), phantom = new PhantomReference<>(a, new ReferenceQueue<>()), empty = new WeakReference<>(null);
    same("get", () -> "" + get(weak) + get(soft) + get(phantom) + get(empty)); same("get of null", () -> get(null)); same("refers", () -> "" + refers(weak, a) + refers(weak, null) + refers(soft, o) + refers(phantom, a) + refers(phantom, o) + refers(empty, null) + refers(empty, a)); same("refers of null", () -> refers(null, a));
    Class<?>[] all = { Object.class, String.class, CharSequence.class, Object[].class, String[].class, int[].class, int.class, void.class, Face.class, Plain.class, Integer.class, int[][].class, Cloneable.class };
    for (Class<?> c : all) {
      same("above " + c.getName(), () -> above(c)); same("instance " + c.getName(), () -> "" + instance(c, a) + instance(c, null) + instance(c, new Object[0]) + instance(c, new String[0]) + instance(c, new int[0]) + instance(c, 5));
      same("assignable " + c.getName(), () -> { StringBuilder b = new StringBuilder(); for (Class<?> d : all) b.append(assignable(c, d) ? 1 : 0); return b; });
    }
    same("above null", () -> above(null)); same("instance of null", () -> instance(null, a)); same("assignable null", () -> assignable(null, String.class)); same("assignable from null", () -> assignable(String.class, null)); same("class of null", () -> of(null)); same("class", () -> "" + of(a) + of(new int[1]) + of(new Object[1][]));
    long[] before = { nanos(), millis() }; same("time goes on", () -> { long n = nanos(), m = millis(); boolean well = n >= before[0] && m >= before[1] - 50 && m - before[1] < 600000; before[0] = n; before[1] = m; return well; });
    same("copy", () -> { Copied c = new Copied(3), d = c.copy(); d.a++; return "" + c.a + d.a + d.b + (d.c == c.c) + (d != c) + (d.hashCode() != c.hashCode()) + d.getClass().getName(); }); same("copy with a finalizer", () -> new Finalized().copy().getClass().getName()); same("no copy", () -> new NotCopied().copy());
    same("copy of a locked one", () -> { Copied c = new Copied(1); synchronized (c) { Copied d = c.copy(); return Thread.holdsLock(c) + " " + Thread.holdsLock(d); } });
    same("copy of arrays", () -> { Object[] x = { a, o, null }; Object[] y = objects(x); String[] s = { "s" }; return "" + (y[1] == o) + y.length + objects(s).getClass().getName() + Arrays.toString(ints(new int[] { 1, 2, 3 })) + Arrays.toString(longs(new long[] { 1L << 40, -1 })) + Arrays.toString(bytes(new byte[] { 1, 2, 3, 4, 5 })) + ints(new int[0]).length + ints(new int[5000]).length; });
    same("copy of null", () -> ints(null));
    MethodHandle clone = MethodHandles.privateLookupIn(Object.class, MethodHandles.lookup()).findSpecial(Object.class, "clone", MethodType.methodType(Object.class), Object.class); same("copy of a reference", () -> { Reference<?> r = (Reference<?>) clone.invoke((Object) new Soft(a)); return r.getClass().getName() + r.get(); });
  }
  public static void main(String[] args) throws Throwable { accesses(); numbers(); natives(); }
}
