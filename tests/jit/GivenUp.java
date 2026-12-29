// release: 27
// timeout: 120
// A method that is compiled again while other threads take its code for the first time stays a compiled one. 150 methods, each with a field of a class that is not
// there yet: one thread gets a method compiled and, by coming to that field again and again, compiled again, just when six others call it first. Then all are timed.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.util.*;
import java.util.concurrent.*;
import static java.lang.constant.ConstantDescs.*;

public class GivenUp {
  public interface Code { int run(int w, int x, int[] t); }
  static final int M = 150, T = 6;
  static class Own extends ClassLoader {
    Own() { super(GivenUp.class.getClassLoader()); }
    protected Class<?> findClass(String n) throws ClassNotFoundException {
      if (!n.startsWith("Late")) throw new ClassNotFoundException(n);
      return define(n, ClassFile.of().build(ClassDesc.of(n), c -> c.withFlags(ClassFile.ACC_PUBLIC).withField("a", CD_int, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC)));
    }
    Class<?> define(String n, byte[] b) { return defineClass(n, b, 0, b.length); }
  }
  static Code make(Own own, int m) throws Exception {
    byte[] b = ClassFile.of().build(ClassDesc.of("Gen" + m), c -> c.withFlags(ClassFile.ACC_PUBLIC).withInterfaceSymbols(ClassDesc.of("GivenUp$Code"))
      .withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_())
      .withMethodBody("run", MethodTypeDesc.of(CD_int, CD_int, CD_int, CD_int.arrayType()), ClassFile.ACC_PUBLIC, x -> {
        x.iload(2).istore(4);
        Label past = x.newLabel(); x.iload(1).ifeq(past).iload(4).getstatic(ClassDesc.of("Late" + m), "a", CD_int).iadd().istore(4).labelBinding(past);
        for (int k = 0; k < 60; k++) {
          x.iload(4).bipush(31).imul().iload(2).loadConstant(k * 1000 + m).ixor().iadd().istore(4);
          Label even = x.newLabel(); x.iload(4).iconst_1().iand().ifeq(even).iload(4).iload(2).bipush(k % 7).ishr().iadd().istore(4).labelBinding(even);
          x.aload(3).bipush(k % 16).dup2().iaload().iload(4).iadd().iastore();
        }
        x.iload(4).ireturn(); }));
    return (Code) own.define("Gen" + m, b).getDeclaredConstructor().newInstance();
  }
  static int warm(int x) { int s = x; for (int i = 0; i < 3; i++) s = s * 31 + i; return s; }
  static volatile int go = -1, sink;
  public static void main(String[] a) throws Exception {
    Own own = new Own(); Code[] code = new Code[M]; for (int m = 0; m < M; m++) code[m] = make(own, m);
    CyclicBarrier bar = new CyclicBarrier(T + 1);
    for (int t = 0; t < T; t++) { int id = t; Thread th = new Thread(() -> { try {
      int[] arr = new int[16]; int s = 0; for (int i = 0; i < 60000; i++) s += warm(i);
      sink += s; bar.await();
      for (int m = 0; m < M; m++) { while (go < m) Thread.onSpinWait(); for (int k = 0; k < id * 400; k++) s += k ^ m; sink += s; s += code[m].run(0, 5, arr); sink += s; }
      bar.await();
    } catch (Exception e) { e.printStackTrace(); } }); th.setDaemon(true); th.start(); }
    int[] arr = new int[16]; int s = 0; for (int i = 0; i < 60000; i++) s += warm(i);
    bar.await();
    for (int m = 0; m < M; m++) {
      for (int i = 0; i < 400; i++) s += code[m].run(0, i, arr);
      go = m; for (int i = 0; i < 60; i++) s += code[m].run(1, i, arr);
      Thread.sleep(2);
    }
    bar.await();
    long[] took = new long[M]; Arrays.fill(took, Long.MAX_VALUE);
    for (int round = 0; round < 8; round++) for (int m = 0; m < M; m++) { long t = System.nanoTime(); for (int i = 0; i < 300; i++) s += code[m].run(0, i, arr); took[m] = Math.min(took[m], System.nanoTime() - t); }
    sink += s; long[] sorted = took.clone(); Arrays.sort(sorted); int slow = 0; for (long t : took) if (t > 6 * sorted[10]) slow++;
    System.out.println("slow for good: " + slow + " of " + M);
  }
}
