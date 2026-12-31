// release: 27
// timeout: 180
// vm: -Xmx128m -XX:+IgnoreUnrecognizedVMOptions -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

// Compiled code and classes that go. A call may remember a class or a method only as long as neither can be another one at the same address, and what remembered it has to be
// empty when its memory is used again. So classes are made, called until the calls are compiled, dropped and collected, over and over: every answer has to be the new one's.
public class UnloadedCalls {
  static final MethodHandles.Lookup L = MethodHandles.lookup(); static final int S = ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC;
  static final int METHODS = 8, CALLERS = 120;
  public interface Many { int m0(); int m1(); int m2(); int m3(); int m4(); int m5(); int m6(); int m7(); }
  public static class K0 implements Many { public int m0() { return 0; } public int m1() { return 1; } public int m2() { return 2; } public int m3() { return 3; } public int m4() { return 4; } public int m5() { return 5; } public int m6() { return 6; } public int m7() { return 7; } }
  public static class K1 implements Many { public int m0() { return 10; } public int m1() { return 11; } public int m2() { return 12; } public int m3() { return 13; } public int m4() { return 14; } public int m5() { return 15; } public int m6() { return 16; } public int m7() { return 17; } }
  public static class K2 extends K0 { } public static class K3 extends K1 { } public static class K4 extends K0 { } public static class K5 extends K1 { }
  public static abstract class Op { public abstract int op(int i); }
  public interface Face { int ask(int i); }

  static void collect() throws InterruptedException { for (int i = 0; i < 3; i++) { System.gc(); Thread.sleep(10); } }

  /** A call site of its own, in a class that can be unloaded: it asks the same few classes for one of their methods. */
  static MethodHandle shortCaller(int method) throws Exception {
    byte[] b = ClassFile.of().build(ClassDesc.of("Asks"), c -> c.withMethodBody("ask", MethodTypeDesc.of(CD_int, ClassDesc.of("UnloadedCalls$Many")), S,
        x -> x.aload(0).invokeinterface(ClassDesc.of("UnloadedCalls$Many"), "m" + method, MethodTypeDesc.of(CD_int)).ireturn()));
    var made = L.defineHiddenClass(b, true);
    return made.findStatic(made.lookupClass(), "ask", MethodType.methodType(int.class, Many.class));
  }
  static int cachesOfDroppedCalls() throws Throwable {
    Many[] of = { new K0(), new K1(), new K2(), new K3(), new K4(), new K5() }; int[] base = { 0, 10, 0, 10, 0, 10 }; int wrong = 0;
    for (int round = 0; round < 8; round++) {
      for (int c = 0; c < CALLERS; c++) {
        int method = (c * 3 + round * 5 + c / 7) % METHODS; MethodHandle ask = shortCaller(method);
        for (int i = 0; i < 90; i++) { int k = (i + c) % of.length; if ((int) ask.invokeExact(of[k]) != base[k] + method) wrong++; }
      }
      collect();
    }
    return wrong;
  }

  /** Callers that stay, whose receiver's class goes: implementations of a class and of an interface, one after another at what may be one address. */
  static byte[] op(boolean face, int k) {
    ClassDesc name = ClassDesc.of(face ? "Answers" : "Gone"), up = face ? CD_Object : ClassDesc.of("UnloadedCalls$Op");
    return ClassFile.of().build(name, c -> {
      c.withFlags(ClassFile.ACC_PUBLIC).withSuperclass(up); if (face) c.withInterfaceSymbols(ClassDesc.of("UnloadedCalls$Face"));
      c.withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(up, INIT_NAME, MTD_void).return_());
      c.withMethodBody(face ? "ask" : "op", MethodTypeDesc.of(CD_int, CD_int), ClassFile.ACC_PUBLIC, x -> x.iload(1).loadConstant(k).iadd().ireturn());
    });
  }
  static Object make(boolean face, int k) throws Throwable { return L.defineHiddenClass(op(face, k), true).lookupClass().getDeclaredConstructor().newInstance(); }
  static MethodHandle[] stayingCallers(boolean face) throws Exception {
    ClassDesc of = ClassDesc.of(face ? "UnloadedCalls$Face" : "UnloadedCalls$Op"); MethodTypeDesc type = MethodTypeDesc.of(CD_int, of, CD_int);
    Class<?> all = L.defineClass(ClassFile.of().build(ClassDesc.of(face ? "StaysFace" : "StaysOp"), c -> { for (int n = 0; n < CALLERS; n++) c.withMethodBody("c" + n, type, S, x -> {
      x.aload(0).iload(1); if (face) x.invokeinterface(of, "ask", MethodTypeDesc.of(CD_int, CD_int)); else x.invokevirtual(of, "op", MethodTypeDesc.of(CD_int, CD_int)); x.ireturn(); }); }));
    MethodHandle[] h = new MethodHandle[CALLERS];
    for (int n = 0; n < CALLERS; n++) h[n] = L.findStatic(all, "c" + n, MethodType.methodType(int.class, face ? Face.class : Op.class, int.class));
    return h;
  }
  static int staying(boolean face) throws Throwable {
    MethodHandle[] callers = stayingCallers(face); int wrong = 0;
    for (int round = 0; round < 6; round++) {
      // One class to a caller while it is compiled, then all go.
      for (int n = round * 20; n < round * 20 + 20; n++) { Object o = make(face, 1000 + n); for (int i = 0; i < 100; i++) wrong += answer(face, callers[n], o, i) != i + 1000 + n ? 1 : 0; }
      collect();
      for (int j = 0; j < 40; j++) { int k = 100000 + round * 100 + j; Object o = make(face, k); for (int n = 0; n < round * 20 + 20; n++) if (answer(face, callers[n], o, j) != j + k) wrong++; }
      collect();
    }
    return wrong;
  }
  static int answer(boolean face, MethodHandle caller, Object o, int i) throws Throwable { return face ? (int) caller.invokeExact((Face) o, i) : (int) caller.invokeExact((Op) o, i); }

  public static void main(String[] args) throws Throwable {
    var loading = java.lang.management.ManagementFactory.getClassLoadingMXBean();
    System.out.println("calls of dropped callers, wrong: " + cachesOfDroppedCalls());
    System.out.println("virtual calls to classes that went, wrong: " + staying(false));
    System.out.println("interface calls to classes that went, wrong: " + staying(true));
    System.out.println("classes unloaded: " + (loading.getUnloadedClassCount() > 500));
  }
}
