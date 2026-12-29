// release: 27
// timeout: 120
// vm: -Xmn2m -Djava.lang.invoke.MethodHandle.COMPILE_THRESHOLD=100
// Method handles of every kind that compiled code calls: static, virtual, special and interface methods, constructors, fields, bound and changed ones, with all types, on several
// classes at one place, on null, and on an object that is not of the interface that the bytecode names. With a threshold for its own forms, so that some are interpreted by Java first.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

public class Links {
  public interface Side { int side(int k); default long twice(long k) { return 2 * k + side(1); } }
  public interface Other { int other(); }
  public static class A implements Side, Other { int n = 3; public int side(int k) { return n + k; } String name(Object o, long l, double d) { return "A" + o + l + d; } public int other() { return 1; } private int own(int k) { return n * k; } protected float f(float x) { return x * n; } static long sum(int a, long b, float c, double d, Object e, byte f, short g, char h, boolean i) { return a + b + (long) c + (long) d + e.hashCode() + f + g + h + (i ? 1 : 0); } }
  public static class B extends A { public int side(int k) { return super.side(k) * 7; } String name(Object o, long l, double d) { return "B" + d + l + o; } public long twice(long k) { return -k; } final int last() { return 5; } }
  public static class C extends B implements Comparable<C> { public int side(int k) { return -k; } public int compareTo(C o) { return 0; } }
  record P(int x, long y) implements Side { public int side(int k) { return x * k; } }
  static final MethodHandles.Lookup L = MethodHandles.lookup();
  static MethodHandle find(String how, Class<?> c, String n, MethodType t) { try { return switch (how) { case "static" -> L.findStatic(c, n, t); case "special" -> MethodHandles.privateLookupIn(c, L).findSpecial(c, n, t, c); default -> L.findVirtual(c, n, t); }; } catch (ReflectiveOperationException e) { throw new Error(e); } }
  static MethodType t(Class<?> r, Class<?>... a) { return MethodType.methodType(r, a); }
  static final MethodHandle SIDE = find("virtual", Side.class, "side", t(int.class, int.class)), TWICE = find("virtual", Side.class, "twice", t(long.class, long.class)), NAME = find("virtual", A.class, "name", t(String.class, Object.class, long.class, double.class)),
    OWN = find("virtual", A.class, "own", t(int.class, int.class)), F = find("virtual", A.class, "f", t(float.class, float.class)), SUM = find("static", A.class, "sum", t(long.class, int.class, long.class, float.class, double.class, Object.class, byte.class, short.class, char.class, boolean.class)),
    SPECIAL = find("special", A.class, "side", t(int.class, int.class)), LAST = find("virtual", B.class, "last", t(int.class)), HASH = find("virtual", Object.class, "hashCode", t(int.class)), TEXT = find("virtual", Side.class, "toString", t(String.class));
  // Constant handles, whose forms are made into one method, and others, where each call finds out.
  static long constant(A a, int i) throws Throwable {
    return (int) SIDE.invokeExact((Side) a, i) + (long) TWICE.invokeExact((Side) a, (long) i) + ((String) NAME.invokeExact(a, (Object) "x", (long) i, i / 2.0)).hashCode() + (int) OWN.invokeExact(a, i) + (long) (float) F.invokeExact(a, i * .5f)
      + (long) SUM.invokeExact(i, 5L, 6f, 7.0, (Object) "e", (byte) 1, (short) 2, 'c', true) + (int) SPECIAL.invokeExact(a, i);
  }
  static int side(MethodHandle h, Side s, int i) throws Throwable { return (int) h.invokeExact(s, i); }
  static Object any(MethodHandle h, Object... a) throws Throwable { return h.invokeWithArguments(a); }
  static Object loose(MethodHandle h, Object a, Object b) throws Throwable { return h.invoke(a, b); }
  static void show(String what, long v) { System.out.println(what + " " + Long.toHexString(v)); }
  interface Asked { Object ask() throws Throwable; }
  static void same(String what, Asked f) {
    String first = null;
    for (int i = 0; i < 600; i++) { String s; try { s = String.valueOf(f.ask()); } catch (Throwable t) { s = t.getClass().getName() + (t.getMessage() == null ? "" : " " + t.getMessage().replaceAll("@[0-9a-f]+|0x[0-9a-f]+", "")); } if (first == null) first = s; else if (!s.equals(first)) { System.out.println(what + " round " + i + ": " + s + ", at first " + first); return; } }
    System.out.println(what + " " + first);
  }
  /** What javac does not write: calls on an object that the verifier lets through, since an interface is any object to it. */
  static Class<?> made() throws Exception {
    ClassDesc self = ClassDesc.of("Loosely"), side = ClassDesc.of("Links$Side"); int s = ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC; ClassDesc mh = CD_MethodHandle;
    return L.defineClass(ClassFile.of().build(self, b -> b.withMethodBody("by", MethodTypeDesc.of(CD_int, CD_Object), s, x -> x.aload(0).iconst_2().invokeinterface(side, "side", MethodTypeDesc.of(CD_int, CD_int)).ireturn())
      .withMethodBody("twice", MethodTypeDesc.of(CD_long, CD_Object), s, x -> x.aload(0).loadConstant(4L).invokeinterface(side, "twice", MethodTypeDesc.of(CD_long, CD_long)).lreturn())
      .withMethodBody("text", MethodTypeDesc.of(CD_String, CD_Object), s, x -> x.aload(0).invokeinterface(side, "toString", MethodTypeDesc.of(CD_String)).areturn())
      .withMethodBody("handle", MethodTypeDesc.of(CD_int, mh, CD_Object), s, x -> x.aload(0).aload(1).iconst_2().invokevirtual(mh, "invokeExact", MethodTypeDesc.of(CD_int, side, CD_int)).ireturn())));
  }
  public static void main(String[] args) throws Throwable {
    A[] all = { new A(), new B(), new C(), new A() { public int side(int k) { return 11; } } }; long r = 0;
    for (int i = 0; i < 2000; i++) r = r * 31 + constant(all[i < 700 ? 0 : i % all.length], i); show("constant", r);
    MethodHandle[] sides = { SIDE, SPECIAL.asType(t(int.class, Side.class, int.class)), MethodHandles.insertArguments(SIDE, 0, new P(3, 4)).asType(t(int.class, int.class)), MethodHandles.dropArguments(MethodHandles.identity(int.class), 0, Side.class), MethodHandles.filterReturnValue(SIDE, MethodHandles.insertArguments(find("static", Math.class, "max", t(int.class, int.class, int.class)), 1, 40)) };
    r = 0; for (int i = 0; i < 4000; i++) { int k = i % 5; if (k == 2) r = r * 31 + (int) sides[2].invokeExact(i); else r = r * 31 + side(sides[k], k == 1 ? all[0] : all[i % 4], i); } show("changing", r);
    r = 0; for (int i = 0; i < 1500; i++) r = r * 31 + any(i % 2 == 0 ? NAME : LAST, i % 2 == 0 ? new Object[] { all[i % 3], i, (long) i, 1.5 } : new Object[] { all[1 + i / 2 % 2] }).hashCode(); show("with a list", r);
    r = 0; for (int i = 0; i < 1500; i++) r = r * 31 + loose(i % 3 == 0 ? OWN : i % 3 == 1 ? SIDE : F, all[i % 4], i % 3 == 2 ? (Object) (float) i : (Object) i).hashCode(); show("with types to change", r);
    MethodHandle create = L.findConstructor(P.class, t(void.class, int.class, long.class)), x = L.findGetter(P.class, "x", int.class), y = L.findGetter(P.class, "y", long.class), n = L.findSetter(A.class, "n", int.class), array = MethodHandles.arrayElementGetter(long[].class), put = MethodHandles.arrayElementSetter(Object[].class);
    r = 0; long[] some = { 4, 5, 6 }; Object[] objects = new Object[3]; for (int i = 0; i < 1500; i++) { P p = (P) create.invokeExact(i, 3L * i); n.invokeExact(all[1], i & 7); put.invokeExact(objects, i % 3, (Object) p); r = r * 31 + (int) x.invokeExact(p) + (long) y.invokeExact(p) + (long) array.invokeExact(some, i % 3) + all[1].side(1) + ((P) objects[i % 3]).x; } show("fields", r);
    MethodHandle loop = MethodHandles.countedLoop(MethodHandles.dropArguments(MethodHandles.constant(int.class, 20), 0, int.class), MethodHandles.identity(int.class), find("static", Links.class, "step", t(int.class, int.class, int.class))), guarded = MethodHandles.catchException(find("static", Links.class, "third", t(int.class, int.class)), ArithmeticException.class, MethodHandles.dropArguments(MethodHandles.constant(int.class, -1), 0, ArithmeticException.class)),
      test = MethodHandles.guardWithTest(find("static", Links.class, "even", t(boolean.class, int.class)), loop, guarded), folded = MethodHandles.foldArguments(find("static", Links.class, "step", t(int.class, int.class, int.class)), test), swapped = MethodHandles.permuteArguments(find("static", Links.class, "step", t(int.class, int.class, int.class)), t(int.class, int.class, int.class), 1, 0);
    r = 0; for (int i = 0; i < 2000; i++) r = r * 31 + (int) test.invokeExact(i) + (int) folded.invokeExact(i) + (int) swapped.invokeExact(i, 3); show("combined", r);
    // The same with whoever comes: null, and another class.
    same("null receiver", () -> side(SIDE, null, 1)); same("null for a virtual", () -> (int) OWN.invokeExact((A) null, 1)); same("null handle", () -> { try { return side(null, all[0], 1); } catch (NullPointerException e) { return "none"; } }); same("wrong type", () -> (long) SIDE.invokeExact((Side) all[0], 1)); same("not a P", () -> loose(SIDE, "text", 1));
    same("text of an interface", () -> (String) TEXT.invokeExact((Side) new P(1, 2))); same("hash", () -> (int) HASH.invokeExact((Object) "h"));
    Class<?> m = made(); MethodHandle by = L.findStatic(m, "by", t(int.class, Object.class)), twice = L.findStatic(m, "twice", t(long.class, Object.class)), text = L.findStatic(m, "text", t(String.class, Object.class)), handle = L.findStatic(m, "handle", t(int.class, MethodHandle.class, Object.class));
    for (Object o : new Object[] { new P(5, 6), "a string", new A(), new int[1], (Other) () -> 4, new C(), null }) { String w = o == null ? "null" : o.getClass().isHidden() ? "lambda" : o.getClass().getName();
      same("by " + w, () -> (int) by.invokeExact(o)); same("twice " + w, () -> (long) twice.invokeExact(o)); if (!(o instanceof int[]) && !(o instanceof A) && !(o instanceof Other)) same("text " + w, () -> (String) text.invokeExact(o)); same("handle " + w, () -> (int) handle.invokeExact(SIDE, o)); }
    r = 0; Object[] turns = { new P(5, 6), all[0], all[1], all[2], all[3], new Object(), "s" }; for (int i = 0; i < 3000; i++) try { Object o = turns[i % (i < 1000 ? 1 : turns.length)]; r = r * 31 + (int) by.invokeExact(o) + (long) twice.invokeExact(o) + (int) handle.invokeExact(SIDE, o); } catch (IncompatibleClassChangeError e) { r = r * 31 + 1; } show("in turns", r);
  }
  static int step(int a, int b) { return a * 3 + b; }
  static int third(int a) { return 100 / (a % 3); }
  static boolean even(int a) { return (a & 1) == 0; }
}
