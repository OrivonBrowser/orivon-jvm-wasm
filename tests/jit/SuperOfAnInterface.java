// release: 27
// timeout: 120
// A.super.f() in an interface, which HotSpot never marks as resolved, in compiled code: the right method, a constructor beside it, and a receiver that is not
// of the interface, which only made classes can bring there.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

public class SuperOfAnInterface {
  interface Case { Object run(int i) throws Throwable; }
  static void check(String what, Case c) {
    Map<String, Integer> seen = new LinkedHashMap<>(); long sum = 0;
    for (int i = 0; i < 30000; i++) {
      Object o; try { o = c.run(i); } catch (Throwable t) { o = t.getClass().getSimpleName(); }
      if (o instanceof Integer n) sum = sum * 31 + n; else seen.putIfAbsent(String.valueOf(o), i);
    }
    System.out.println(what + ": " + sum + " " + seen.keySet());
  }
  public interface A {
    default int f(int x) { int r = x; for (int i = 0; i < 20; i++) r = r * 31 + i; return r; }
    default int small(int x) { return x + 1; }
    default String who() { return "A " + getClass().getSimpleName().length(); }
  }
  interface B extends A {
    default int f(int x) { return A.super.f(x) + 1; }
    default int small(int x) { return A.super.small(x) * 3; }
    default String who() { return "B " + A.super.who(); }
    default Object made(int x) { StringBuilder b = new StringBuilder(); b.append(x % 7); return new int[] { b.length() }.length + b.toString(); }
    private int own(int x) { return x ^ 5; }
    default int calls(int x) { return own(x) + this.own(x + 1); }
  }
  interface C extends B { default int f(int x) { return B.super.f(x) * 2; } default int small(int x) { return B.super.small(x) + small2(x); } private int small2(int x) { return x & 3; } }
  static class AB implements B { }
  static class AC implements C { }
  static class Both extends AB implements C { public int f(int x) { return C.super.f(x) - super.f(x); } }

  public interface P { default int g(int x) { return x * 5; } }
  public static class Plain implements P { }
  static final ClassDesc M = ClassDesc.of("Made");
  static final MethodTypeDesc INT = MethodTypeDesc.of(CD_int, CD_int), WITH = MethodTypeDesc.of(CD_int, CD_Object, CD_int);
  static class Loader extends ClassLoader { Loader() { super(SuperOfAnInterface.class.getClassLoader()); } Class<?> define(String n, byte[] b) { return defineClass(n, b, 0, b.length); } }

  public static void main(String[] args) throws Throwable {
    A ab = new AB(), ac = new AC(), both = new Both(); A[] all = { ab, ac, both };
    check("one class", i -> ab.f(i));
    check("two deep", i -> ac.f(i));
    check("from a class too", i -> both.f(i));
    check("three classes", i -> all[i % 3].f(i));
    check("small", i -> all[i % 3].small(i));
    check("strings", i -> all[i % 3].who());
    check("a constructor", i -> ((B) all[i % 3]).made(i));
    check("private ones", i -> ((B) all[i % 3]).calls(i));
    // interface Made extends P { static int on(Object o, int x) { return <(Made) o>.P.super.g(x); } }: the verifier takes any object for an interface.
    ClassDesc p = ClassDesc.ofDescriptor(P.class.descriptorString());
    Loader l = new Loader();
    Class<?> made = l.define("Made", ClassFile.of().build(M, b -> { b.withFlags(ClassFile.ACC_PUBLIC | ClassFile.ACC_INTERFACE | ClassFile.ACC_ABSTRACT).withInterfaceSymbols(p);
      for (String s : new String[] { "on", "again", "last" }) b.withMethodBody(s, WITH, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC,
        x -> x.aload(0).invokestatic(M, "any", MethodTypeDesc.of(M, CD_Object), true).iload(1).invokespecial(p, "g", INT, true).ireturn());
      b.withMethodBody("any", MethodTypeDesc.of(M, CD_Object), ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> x.aload(0).areturn()); }));
    Class<?> good = l.define("Good", ClassFile.of().build(ClassDesc.of("Good"), b -> b.withFlags(ClassFile.ACC_PUBLIC).withInterfaceSymbols(M)
      .withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_())));
    Object right = good.getDeclaredConstructor().newInstance(), wrong = new Plain();
    MethodType t = MethodType.methodType(int.class, Object.class, int.class);
    MethodHandles.Lookup k = MethodHandles.lookup();
    MethodHandle on = k.findStatic(made, "on", t), again = k.findStatic(made, "again", t), last = k.findStatic(made, "last", t);
    check("of the interface", i -> (int) on.invokeExact(right, i));
    check("not of it, now and then", i -> (int) on.invokeExact(i % 1000 == 999 ? wrong : right, i));
    check("not of it, once hot", i -> (int) again.invokeExact(i > 20000 ? wrong : right, i));
    check("null, once hot", i -> (int) last.invokeExact(i > 20000 ? null : right, i));
  }
}
