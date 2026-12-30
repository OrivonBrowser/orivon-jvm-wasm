// release: 27
// timeout: 120
// Not here: a String or an array as the receiver of toString and getClass, where desktop Java answers one thing with -Xint and another with C2.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

// Object's methods through an interface, at a place that a good receiver has passed before.
public class ThroughAnInterface {
  static final int N = 30000;
  interface Case { Object run(int i) throws Throwable; }
  static void check(String what, Case c) {
    Map<String, Integer> seen = new LinkedHashMap<>();
    for (int i = 0; i < N; i++) { String s; try { s = String.valueOf(c.run(i)); } catch (Throwable t) { s = t.getClass().getSimpleName(); } if (!seen.containsKey(s)) seen.put(s, i); }
    System.out.println(what + ": " + seen.keySet());
  }
  static final ClassDesc HID = ClassDesc.of("Hides"), OPEN = ClassDesc.of("Open"), CALLS = ClassDesc.of("Calls"), I2 = ClassDesc.of("Named");
  static final MethodTypeDesc STR = MethodTypeDesc.of(CD_String);
  static class Loader extends ClassLoader { Loader() { super(ThroughAnInterface.class.getClassLoader()); } Class<?> define(String n, byte[] b) { return defineClass(n, b, 0, b.length); } }
  public static void main(String[] a) throws Throwable {
    Loader l = new Loader();
    ClassFile cf = ClassFile.of();
    l.define("Named", cf.build(I2, b -> b.withFlags(ClassFile.ACC_PUBLIC | ClassFile.ACC_INTERFACE | ClassFile.ACC_ABSTRACT).withMethod("own", STR, ClassFile.ACC_PUBLIC | ClassFile.ACC_ABSTRACT, m -> {})));
    for (int k = 0; k < 2; k++) { int flags = k == 0 ? 0 : ClassFile.ACC_PUBLIC; ClassDesc c = k == 0 ? HID : OPEN;
      l.define(k == 0 ? "Hides" : "Open", cf.build(c, b -> b.withFlags(ClassFile.ACC_PUBLIC).withInterfaceSymbols(I2)
        .withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_())
        .withMethodBody("own", STR, flags, x -> x.loadConstant("own").areturn())
        .withMethodBody("toString", STR, flags, x -> x.loadConstant("mine").areturn()))); }
    MethodTypeDesc of = MethodTypeDesc.of(CD_String, CD_Object);
    l.define("Calls", cf.build(CALLS, b -> { b.withFlags(ClassFile.ACC_PUBLIC);
      for (String s : new String[] { "a", "b", "c" }) b
        .withMethodBody(s + "String", of, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> x.aload(0).invokestatic(CALLS, "any", MethodTypeDesc.of(I2, CD_Object)).invokeinterface(I2, "toString", STR).areturn())
        .withMethodBody(s + "Own", of, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> x.aload(0).invokestatic(CALLS, "any", MethodTypeDesc.of(I2, CD_Object)).invokeinterface(I2, "own", STR).areturn())
        .withMethodBody(s + "Class", MethodTypeDesc.of(CD_Class, CD_Object), ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> x.aload(0).invokestatic(CALLS, "any", MethodTypeDesc.of(I2, CD_Object)).invokeinterface(I2, "getClass", MethodTypeDesc.of(CD_Class)).areturn());
      b.withMethodBody("any", MethodTypeDesc.of(I2, CD_Object), ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> x.aload(0).areturn()); }));
    Class<?> calls = l.loadClass("Calls"); Object open = l.loadClass("Open").getDeclaredConstructor().newInstance(), hides = l.loadClass("Hides").getDeclaredConstructor().newInstance();
    MethodType t = MethodType.methodType(String.class, Object.class), tc = MethodType.methodType(Class.class, Object.class);
    MethodHandles.Lookup k = MethodHandles.lookup();
    MethodHandle s1 = k.findStatic(calls, "aString", t), s2 = k.findStatic(calls, "bString", t), s3 = k.findStatic(calls, "cString", t), o1 = k.findStatic(calls, "aOwn", t), o2 = k.findStatic(calls, "bOwn", t), c1 = k.findStatic(calls, "aClass", tc);
    Object ints = new int[2];
    check("toString: first public, then not", i -> (String) s1.invokeExact(i < 2000 || i % 2 == 0 ? open : hides));
    check("own: first public, then not", i -> (String) o1.invokeExact(i < 2000 || i % 2 == 0 ? open : hides));
    check("own: first public, then an array", i -> (String) o2.invokeExact(i < 2000 || i % 2 == 0 ? open : ints));
  }
}
