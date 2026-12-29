// release: 27
// timeout: 120
// vm: --sun-misc-unsafe-memory-access=allow
// Places where the compiler decides, each from its other side: methods of a class that is loaded and no more, what looks like a getter and is none, the first place of a table of methods,
// objects that may not be made or copied without the VM, a switch as sparse as a table may be, one block more than it takes.
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static java.lang.constant.ConstantDescs.*;

public class Edges {
  static final MethodHandles.Lookup L = MethodHandles.lookup(); static final MethodTypeDesc II = MethodTypeDesc.of(CD_int, CD_int); static final int S = ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC;
  interface Asked { Object ask(int i) throws Throwable; }
  static void rounds(String what, int n, Asked f) {
    long r = 0; Map<String, Integer> thrown = new TreeMap<>();
    for (int i = 0; i < n; i++) try { r = r * 31 + String.valueOf(f.ask(i)).hashCode(); } catch (Throwable t) { thrown.merge(t.getClass().getSimpleName(), 1, Integer::sum); }
    System.out.println(what + " " + Long.toHexString(r) + (thrown.isEmpty() ? "" : " " + thrown));
  }
  // Loaded by whoever names them, linked by the first object: which comes late, after code was made for calls that met only null.
  static final class Getter { final int pad = 1; int f = 41; Object o = "o"; int get() { return f; } Object object() { return o; } int two(int k) { return f * k + pad; } static int count; void nothing() {} }
  static final class Linked { long pad = 3; int f = 43; Object o = "p"; int get() { return f; } Object object() { return o; } int two(int k) { return f * k; } }
  static class Open { int f = 47; int get() { return f; } int two(int k) { return f + k; } }
  static class Private { int f = 53; private int own() { return f; } static int of(Private p) { return p.own(); } }
  static int get(Getter g) { return g.get(); }
  static Object object(Getter g) { return g.object(); }
  static int two(Getter g, int k) { return g.two(k); }
  static int nothing(Getter g) { g.nothing(); return 7; }
  static int get(Linked g) { return g.get(); }
  static Object object(Linked g) { return g.object(); }
  static int two(Linked g, int k) { return g.two(k); }
  static int get(Open g) { return g.get(); }
  static int two(Open g, int k) { return g.two(k); }

  /** All of Object's own methods that a class may write anew. */
  static class Own implements Cloneable {
    int n; Own(int n) { this.n = n; }
    public int hashCode() { return n + 1; } public boolean equals(Object o) { return o instanceof Own w && w.n == n; } public String toString() { return "own" + n; } protected void finalize() { n += 3; } public Object clone() { return n; }
    static int end(Own o) throws Throwable { o.finalize(); return o.n; } static Object copy(Own o) { return o.clone(); }
  }
  static class Other extends Own { Other(int n) { super(n); } public int hashCode() { return n * 5; } public boolean equals(Object o) { return o == this; } public String toString() { return "other" + n; } protected void finalize() { n ^= 9; } public Object clone() { return -n; } }
  static int hash(Object o) { return o.hashCode(); }
  static boolean same(Object a, Object b) { return a.equals(b); }
  static String text(Object o) { return o.toString(); }

  /** Small enough to go into their callers, one for each kind of array and of first local. */
  static void put(float[] a, int i, float v) { a[i] = v; } static void put(double[] a, int i, double v) { a[i] = v; } static void put(short[] a, int i, int v) { a[i] = (short) v; } static void put(char[] a, int i, int v) { a[i] = (char) v; }
  static void put(byte[] a, int i, int v) { a[i] = (byte) v; } static void put(boolean[] a, int i, boolean v) { a[i] = v; } static void put(long[] a, int i, long v) { a[i] = v; } static void put(int[] a, int i, int v) { a[i] = v; } static void put(Object[] a, int i, Object v) { a[i] = v; }
  static final float[] fs = new float[8]; static final double[] ds = new double[8]; static final short[] ss = new short[8]; static final char[] cs = new char[8]; static final byte[] bs = new byte[8]; static final boolean[] zs = new boolean[8]; static final long[] ls = new long[8]; static final int[] is = new int[8]; static final String[] os = new String[8];
  static String puts(int i) {
    int k = i & 7; put(fs, k, i + 0.5f); put(ds, k, i / 3.0); put(ss, k, i * 777); put(cs, k, i * 999); put(bs, k, i * 55); put(zs, k, (i & 3) == 1); put(ls, k, i * 5555555555L); put(is, k, -i); put(os, k, k == 3 ? null : "s");
    int from = i + 5 & 7; return fs[from] + " " + ds[from] + " " + ss[from] + " " + (int) cs[from] + " " + bs[from] + " " + zs[from] + " " + ls[from] + " " + is[from] + " " + os[from];
  }
  /** What comes after the store may throw: then nothing may be stored twice, or be missing. */
  static int late(int[] a, int i, int[] b) { a[i & 7] += 3; return b[i]; }
  static double first(double a, int i) { double b = a; a = a * 2 + i; for (int k = 0; k < 3; k++) a = a - k * b; return a; }
  static float first(float a, int i) { float b = a; a = a * 2 + i; for (int k = 0; k < 3; k++) a = a - k * b; return a; }
  static long first(long a, int i) { long b = a; a = a * 2 + i; for (int k = 0; k < 3; k++) a = a - k * b; return a; }
  static Object first(Object a, int i) { Object b = a; a = i % 2 == 0 ? "even" : a; for (int k = 0; k < 3; k++) a = k == i % 4 ? b : a; return a; }
  static final AtomicInteger made = new AtomicInteger(); static class Made { int n = 5; protected void finalize() { made.addAndGet(n); } }
  static int makes(int i) { return new Made().n + i; }

  // What a small method finds out about its argument on one way through it says nothing about its caller's, nor about another argument.
  static final class N { int n = 8; N next; }
  static int safe(N x) { return x == null ? 5 : x.n; }
  static int after(N x) { int r = safe(x); return r + x.n; }
  static int both(N a, N b) { return a.n + b.n; }
  static int callsBoth(N a, N b) { return both(a, b) + 1; }
  static int below(N a, N b) { N c = a; return c.n + (b == null ? 1 : 0) + safe(b) + b.n; }

  public interface One { int one(int i); }
  static int one(One o, int i) { return o.one(i); }
  public interface Above { default int above(int i) { return i * 3; } int below(int i); } public interface Under extends Above { }
  public static class Has implements Above { public int below(int i) { return i + 1; } public int hashCode() { return 5; } } public static class HasBoth extends Has implements Under, Runnable { public int below(int i) { return i + 2; } public void run() {} }
  static final MethodType II2 = MethodType.methodType(int.class, int.class);
  static MethodHandle asksSmall;
  static MethodHandle ii2() throws Exception {
    MethodTypeDesc type = MethodTypeDesc.of(CD_int, CD_Object, CD_int); ClassDesc under = ClassDesc.of("Edges$Under");
    Class<?> c = define("Asks", b -> b.withMethodBody("ask", type, S, x -> x.aload(0).checkcast(ClassDesc.of("Edges$Above")).astore(2).aload(2).iload(1).invokeinterface(under, "below", II).aload(2).iload(1).invokeinterface(under, "above", II).iadd().ireturn()).withMethodBody("small", MethodTypeDesc.of(CD_int, CD_Object), S, x -> x.aload(0).invokeinterface(under, "hashCode", MethodTypeDesc.of(CD_int)).ireturn())
      .withMethodBody("asksSmall", type, S, x -> x.aload(0).invokestatic(ClassDesc.of("Asks"), "small", MethodTypeDesc.of(CD_int, CD_Object)).iconst_0().imul().iload(1).iadd().ireturn()));
    asksSmall = L.findStatic(c, "asksSmall", MethodType.methodType(int.class, Object.class, int.class)); return L.findStatic(c, "ask", MethodType.methodType(int.class, Object.class, int.class));
  }
  // Small methods that change something, each in a way of its own, before what may throw: a caller that begins them again would change it twice.
  static final class Count { int n; long at; Count next; }
  static sun.misc.Unsafe unsafe; static long offset;
  @SuppressWarnings("removal") static int puts(Count c, int i, int[] b) { unsafe.putInt(c, offset, unsafe.getInt(c, offset) + 1); return b[i]; }
  @SuppressWarnings("removal") static int adds(Count c, int i, int[] b) { unsafe.getAndAddInt(c, offset, 1); return b[i]; }
  static int shifts(int[] a, int i, int[] b) { System.arraycopy(a, 0, a, 1, 7); return b[i]; }
  static int inner(Count c) { return c.n & 1; }
  static int outer(Count c, boolean first) { if (first) { c.n++; return 1; } return inner(c); }
  static int top(Count c, boolean first, int i, int[] b) { return outer(c, first) + b[i]; }
  static int asksTop(Count c, int i, int[] b) { return top(c, i % 3 != 0, i, b) + 1; }
  /** The same with the ways the other way round. */
  static int outer2(Count c, boolean first) { if (!first) return inner(c); c.n++; return 1; }
  static int top2(Count c, boolean first, int i, int[] b) { return outer2(c, first) + b[i]; }
  static int asksTop2(Count c, int i, int[] b) { return top2(c, i % 3 != 0, i, b) + 1; }
  // Small methods that call one that takes a lock, which is no small one whatever its size.
  static int shared; static synchronized int locked(int n) { shared += n; return shared; } static int viaSmall(int n) { return locked(n); } static int asksLocked(int n) { return viaSmall(n) + 1; }
  static void together() throws Exception { Thread[] all = new Thread[4]; for (int t = 0; t < 4; t++) { all[t] = new Thread(() -> { for (int i = 0; i < 100_000; i++) asksLocked(1); }); all[t].start(); } for (Thread t : all) t.join(); System.out.println("together " + shared); }
  /** Made by the interpreter, when Object's own constructor is compiled code for long. */
  static final AtomicInteger cold = new AtomicInteger(); static class Cold { protected void finalize() { cold.incrementAndGet(); } }
  static int asksPuts(Count c, int i, int[] b) { return puts(c, i, b) + 1; }
  static int asksAdds(Count c, int i, int[] b) { return adds(c, i, b) + 1; }
  static int asksShifts(int[] a, int i, int[] b) { a[0] = i; return shifts(a, i, b) + 1; }

  /** Getters of every type, for fields with all their bits. */
  static final class Fields { boolean z; byte b; short s; char c; int i; long j; float f; double d; Object o; boolean z() { return z; } byte b() { return b; } short s() { return s; } char c() { return c; } int i() { return i; } long j() { return j; } float f() { return f; } double d() { return d; } Object o() { return o; }
    void set(long v) { z = (v & 1) != 0; b = (byte) v; s = (short) v; c = (char) v; i = (int) v; j = v; f = v; d = v; o = (v & 2) == 0 ? null : "o"; } }
  static String all(Fields f) { int c = f.c(), b = f.b(), s = f.s(), z = f.z() ? 1 : 0; return z + " " + b + " " + s + " " + c + " " + f.i() + " " + f.j() + " " + f.f() + " " + f.d() + " " + f.o(); }

  public static volatile int go; public static volatile long turns;
  /** Loops that only a switch closes: what another thread asks of all, a collection, has to get through to them. */
  static void spins(MethodHandle loop) throws Exception {
    go = 1; int[] said = new int[1]; Thread t = new Thread(() -> { try { said[0] = (int) loop.invokeExact(7); } catch (Throwable e) { said[0] = -1; } }); t.start(); for (int i = 0; i < 5; i++) { Thread.sleep(40); System.gc(); } go = 0; t.join(); System.out.println("spins " + said[0]);
  }

  public static int plain(int i) { while (go == 1) i ^= 1; return 5; }
  static int counted(int i) { int n = 0; for (int k = 0; go == 1; k++) if ((k & 1) == 0) n++; else n--; return 4 + (n & 0); }
  /** The switch is the way into the loop, which needs objects that a call before it may have moved. */
  static int afterCall(int k, N o, int n) { int r = many(k).length(); switch (k & 3) { default: return 1; case 0: case 2: } while (n > 0) { r = r * 31 + o.n; n--; } return r; }
  static String many(int k) { return "a" + new int[k % 200 + 1].length; }
  /** The two ways on from a condition, with values below it on the stack that both take on. */
  static int below(int i, N o) { return i * 3 + o.n + (i % 3 == 0 ? many(i).length() : o.n) * (i % 2 == 0 ? o.n : many(i).length()) + (many(i).length() > 3 ? 1 : i); }
  static int none(One o, int i) { return o.one(i); }

  static abstract class Abstract { int n = 5; }
  static class Plain { int n = 6; long m; }
  static final AtomicInteger ended = new AtomicInteger();
  static class Ending implements Cloneable { int n = 4; protected void finalize() { ended.incrementAndGet(); } Ending copy() throws CloneNotSupportedException { return (Ending) clone(); } }

  static Class<?> define(String name, java.util.function.Consumer<ClassBuilder> c) throws Exception { return L.defineClass(ClassFile.of().build(ClassDesc.of(name), c)); }
  static MethodHandle ii(Class<?> c, String n) throws Exception { return L.findStatic(c, n, MethodType.methodType(int.class, int.class)); }

  public static void main(String[] args) throws Throwable {
    var theUnsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); theUnsafe.setAccessible(true); unsafe = (sun.misc.Unsafe) theUnsafe.get(null);
    // First null alone, then objects.
    rounds("getter of null", 2000, i -> get((Getter) null)); rounds("object of null", 2000, i -> object((Getter) null)); rounds("two of null", 2000, i -> two((Getter) null, i)); rounds("nothing of null", 2000, i -> nothing(null));
    Linked linked = new Linked();
    rounds("linked getter of null", 2000, i -> get((Linked) null)); rounds("linked object of null", 2000, i -> object((Linked) null)); rounds("linked two of null", 2000, i -> two((Linked) null, i));
    rounds("open getter of null", 2000, i -> get((Open) null)); rounds("open two of null", 2000, i -> two((Open) null, i)); rounds("private of null", 2000, i -> Private.of(null));
    Getter getter = new Getter(); Open open = new Open(); Private own = new Private();
    rounds("getter", 2000, i -> get(getter)); rounds("object", 2000, i -> object(getter)); rounds("two", 2000, i -> two(getter, i)); rounds("nothing", 2000, i -> nothing(getter)); rounds("linked", 2000, i -> get(linked) + two(linked, i) + "" + object(linked)); rounds("open", 2000, i -> get(open) + two(open, i)); rounds("private", 2000, i -> Private.of(own));

    Class<?> g = define("Looks", b -> { ClassDesc me = ClassDesc.of("Looks"); b.withField("f", CD_int, ClassFile.ACC_PUBLIC);
      b.withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).aload(0).bipush(77).putfield(me, "f", CD_int).return_());
      b.withMethodBody("none", MethodTypeDesc.of(CD_int), ClassFile.ACC_PUBLIC | ClassFile.ACC_FINAL, x -> x.aconst_null().getfield(me, "f", CD_int).ireturn());
      b.withMethodBody("get", MethodTypeDesc.of(CD_int), ClassFile.ACC_PUBLIC | ClassFile.ACC_FINAL, x -> x.aload(0).getfield(me, "f", CD_int).ireturn());
      b.withMethodBody("asks", II, S, x -> x.new_(me).dup().invokespecial(me, INIT_NAME, MTD_void).invokevirtual(me, "none", MethodTypeDesc.of(CD_int)).iload(0).iadd().ireturn());
      b.withMethodBody("asks2", II, S, x -> x.new_(me).dup().invokespecial(me, INIT_NAME, MTD_void).invokevirtual(me, "get", MethodTypeDesc.of(CD_int)).iload(0).iadd().ireturn()); });
    MethodHandle asks = ii(g, "asks"), asks2 = ii(g, "asks2"); rounds("a field of null", 2000, i -> (int) asks.invokeExact(i)); rounds("a field of this", 2000, i -> (int) asks2.invokeExact(i));

    Own[] of = { new Own(1), new Other(2), new Own(3), new Own(1) };
    for (int kinds : new int[] { 1, 4 }) { String k = " of " + kinds; rounds("hashCode" + k, 3000, i -> hash(of[i % kinds])); rounds("equals" + k, 3000, i -> same(of[i % kinds], of[i / 4 % 4])); rounds("toString" + k, 3000, i -> text(of[i % kinds])); rounds("finalize" + k, 3000, i -> Own.end(of[i % kinds])); rounds("clone" + k, 3000, i -> Own.copy(of[i % kinds])); }

    new Abstract() {};
    rounds("an abstract one", 2000, i -> unsafe.allocateInstance(Abstract.class)); rounds("an interface", 2000, i -> unsafe.allocateInstance(Asked.class)); rounds("a class", 2000, i -> unsafe.allocateInstance(Class.class).hashCode() * 0);
    rounds("an array", 2000, i -> unsafe.allocateInstance(int[].class)); rounds("a plain one", 2000, i -> ((Plain) unsafe.allocateInstance(Plain.class)).n + ((Plain) unsafe.allocateInstance(Plain.class)).m);
    Ending first = new Ending(); rounds("copies", 3000, i -> first.copy().n); for (int i = 0; i < 400 && ended.get() < 3000; i++) { System.gc(); Thread.sleep(25); } System.out.println("ended " + ended + " " + first.n);

    offset = unsafe.objectFieldOffset(Count.class.getDeclaredField("n"));
    int[] few = new int[2000]; Count c1 = new Count(), c2 = new Count(), c3 = new Count(); int[] row = new int[8];
    rounds("puts", 3000, i -> asksPuts(c1, i, few)); rounds("adds", 3000, i -> asksAdds(c2, i, few)); rounds("shifts", 3000, i -> { try { return asksShifts(row, i, few); } catch (ArrayIndexOutOfBoundsException e) { return Arrays.toString(row); } }); rounds("top", 3000, i -> asksTop(c3, i, few)); Count c4 = new Count(); rounds("top the other way", 3000, i -> asksTop2(c4, i, few)); System.out.println("counted " + c1.n + " " + c2.n + " " + c3.n + " " + c4.n); together();
    for (int i = 0; i < 100; i++) new Cold(); for (int i = 0; i < 400 && cold.get() < 100; i++) { System.gc(); Thread.sleep(25); } System.out.println("cold " + cold);
    Fields bits = new Fields(); rounds("getters", 3000, i -> { bits.set(i * 0x9E3779B97F4A7C15L); return all(bits); }); rounds("getters of -1", 3000, i -> { bits.set(-1 - i); return all(bits); });
    Class<?> lo = define("Loops", b -> { ClassDesc me = ClassDesc.of("Edges");
      // while (go) by a table alone; and with a lookup; and a switch that is the way into a loop, which needs what nothing has read before it.
      b.withMethodBody("table", II, S, x -> { Label top = x.newLabel(), end = x.newLabel(); x.labelBinding(top).iinc(0, 1).getstatic(me, "go", CD_int).tableswitch(1, 2, end, List.of(SwitchCase.of(1, top), SwitchCase.of(2, end))).labelBinding(end).bipush(5).ireturn(); });
      b.withMethodBody("lookup", II, S, x -> { Label top = x.newLabel(), end = x.newLabel(); x.labelBinding(top).iinc(0, 1).getstatic(me, "go", CD_int).lookupswitch(end, List.of(SwitchCase.of(1, top), SwitchCase.of(1000, end))).labelBinding(end).bipush(6).ireturn(); });
      b.withMethodBody("into", MethodTypeDesc.of(CD_int, CD_int, CD_int, CD_long), S, x -> { Label top = x.newLabel(), out = x.newLabel(), other = x.newLabel(); x.iload(0).tableswitch(0, 2, other, List.of(SwitchCase.of(0, top), SwitchCase.of(1, other), SwitchCase.of(2, top)));
        x.labelBinding(top).iload(1).ifle(out).iinc(1, -1).lload(2).loadConstant(3L).lmul().lstore(2).goto_(top).labelBinding(out).lload(2).l2i().ireturn().labelBinding(other).iload(1).ireturn(); }); });
    spins(L.findStatic(Edges.class, "plain", MethodType.methodType(int.class, int.class))); spins(L.findStatic(Edges.class, "counted", MethodType.methodType(int.class, int.class)));
    N some2 = new N(); rounds("a loop after a call", 5000, i -> afterCall(i, some2, i % 7)); rounds("ways with a stack", 5000, i -> below(i, some2));
    One lacks = (One) define("Lacks", b -> b.withInterfaceSymbols(ClassDesc.of("Edges$One")).withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_())).getDeclaredConstructor().newInstance(); One hasIt = i -> i + 1;
    MethodHandle face = L.findVirtual(One.class, "one", II2); rounds("a method that is not there", 3000, i -> none(i % 3 == 0 ? lacks : hasIt, i)); rounds("and by a handle", 3000, i -> { One o = i % 3 == 0 ? lacks : hasIt; int said = (int) face.invokeExact(o, i); return said; });
    spins(ii(lo, "table")); spins(ii(lo, "lookup")); MethodHandle into = L.findStatic(lo, "into", MethodType.methodType(int.class, int.class, int.class, long.class)); rounds("into a loop", 5000, i -> (int) into.invokeExact(i & 3, i % 11, i * 5555555555L));
    N some1 = new N(); rounds("after a safe one", 3000, i -> after(i % 3 == 0 ? null : some1)); rounds("after a safe null", 3000, i -> after(null)); rounds("the other one", 3000, i -> callsBoth(some1, i % 3 == 0 ? null : some1)); rounds("the other null", 3000, i -> callsBoth(some1, null)); rounds("below", 3000, i -> below(some1, i % 5 == 0 ? null : some1));
    Class<?> t = define("This", b -> { ClassDesc me = ClassDesc.of("This"); b.withField("f", CD_int, ClassFile.ACC_PUBLIC); b.withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_());
      // `this` is written over, by the long form of the instruction and the wide one.
      for (Opcode o : new Opcode[] { Opcode.ASTORE, Opcode.ASTORE_W, Opcode.ASTORE_0 }) b.withMethodBody("m" + o, MethodTypeDesc.of(CD_int), ClassFile.ACC_PUBLIC, x -> x.aconst_null().with(o == Opcode.ASTORE_0 ? StoreInstruction.of(TypeKind.REFERENCE, 0) : StoreInstruction.of(o, 0)).aload(0).getfield(me, "f", CD_int).ireturn()); });
    Object that = t.getDeclaredConstructor().newInstance(); for (String m : new String[] { "mASTORE", "mASTORE_W", "mASTORE_0" }) { MethodHandle h = L.findVirtual(t, m, MethodType.methodType(int.class)).asType(MethodType.methodType(int.class, Object.class)); rounds(m, 1500, i -> (int) h.invokeExact(that)); }
    // More classes at one call than there are places to remember them.
    One[] ones = new One[2500]; for (int j = 0; j < ones.length; j++) { int k = j * 7 + 1; ones[j] = (One) L.defineHiddenClass(ClassFile.of().build(ClassDesc.of("Hidden"), b -> { b.withInterfaceSymbols(ClassDesc.of("Edges$One")).withFlags(ClassFile.ACC_PUBLIC);
      b.withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_()).withMethodBody("one", II, ClassFile.ACC_PUBLIC, x -> x.iload(1).loadConstant(k).ixor().ireturn()); }), true).lookupClass().getDeclaredConstructor().newInstance(); }
    int wrong = 0; for (int round = 0; round < 12; round++) for (int j = 0; j < ones.length; j++) if (one(ones[j], round) != (round ^ (j * 7 + 1))) wrong++; System.out.println("wrong ones " + wrong);
    // An interface that the object does not have, for a method that it does: from one that it has.
    Object has = new Has(); MethodHandle ask = ii2(); rounds("not of the interface", 2000, i -> (int) ask.invokeExact(i % 4 == 3 ? has : (Object) new HasBoth(), i)); rounds("Object's own method", 2000, i -> (int) asksSmall.invokeExact(i % 4 == 3 ? has : (Object) new HasBoth(), i)); rounds("never of it", 2000, i -> (int) ask.invokeExact(has, i));
    rounds("small stores", 5000, Edges::puts); int[] seen = new int[8], some = new int[1500]; rounds("a store and a throw", 3000, i -> late(seen, i, some)); System.out.println(Arrays.toString(seen));
    rounds("first double", 3000, i -> first(i / 7.0, i)); rounds("first float", 3000, i -> first(i / 7f, i)); rounds("first long", 3000, i -> first(i * 77777777777L, i)); rounds("first object", 3000, i -> first((Object) "it", i));
    rounds("made", 3000, Edges::makes); for (int i = 0; i < 400 && made.get() < 15000; i++) { System.gc(); Thread.sleep(25); } System.out.println("made " + made);

    int[][] keys = { { 0, 1, 2, 18 }, { 0, 1, 2, 19 }, { 0, 1, 2, 20 }, { -5, 0, 7, 13, 17 }, { -5, 0, 7, 13, 18 }, { -5, 0, 7, 13, 19 }, { Integer.MIN_VALUE, 0, 1, Integer.MAX_VALUE }, { 1, 2, 3 }, { 1, 2, 3, 4 }, { 1, 2, 3, 4, 400 } };
    Class<?> sw = define("Sparse", b -> { for (int n = 0; n < keys.length; n++) { int[] k = keys[n]; b.withMethodBody("s" + n, II, S, x -> { Label other = x.newLabel(); List<SwitchCase> cases = new ArrayList<>(); for (int key : k) cases.add(SwitchCase.of(key, x.newLabel()));
      x.iload(0).lookupswitch(other, cases); for (int j = 0; j < k.length; j++) x.labelBinding(cases.get(j).target()).loadConstant(j * 10 + 1).ireturn(); x.labelBinding(other).loadConstant(-1).ireturn(); }); } });
    for (int n = 0; n < keys.length; n++) { MethodHandle s = ii(sw, "s" + n); int[] k = keys[n]; rounds("switch " + Arrays.toString(k), 3000, i -> { int r = 0; for (int key : k) r = r * 7 + (int) s.invokeExact(key + i % 5 - 2); return r * 7 + (int) s.invokeExact(i % 40 - 10); }); }

    Class<?> bl = define("Many", b -> { for (int n : new int[] { 748, 749, 750, 751, 900 }) b.withMethodBody("b" + n, II, S, x -> { for (int j = 0; j < n; j++) { Label l = x.newLabel(); x.iload(0).ifgt(l).iinc(0, j % 5 + 1).labelBinding(l); if (j % 97 == 0) x.iinc(0, -40); } x.iload(0).ireturn(); }); });
    for (int n : new int[] { 748, 749, 750, 751, 900 }) { MethodHandle s = ii(bl, "b" + n); rounds("blocks " + n, 1500, i -> (int) s.invokeExact(i % 60)); }
  }
}
