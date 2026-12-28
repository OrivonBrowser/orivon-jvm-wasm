// release: 27
// timeout: 120
// More hot methods than the compiler has room near by for (8,192), and then others: each has to answer, also in a thread that comes late.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import static java.lang.constant.ConstantDescs.*;

public class ManyMethods {
  static final int CLASSES = 130, METHODS = 100, CALLS = 260;
  /** Methods m0 to m99 of (int) -> int, each its own sum, and all(int), which calls them. */
  static byte[] make(int c) {
    ClassDesc self = ClassDesc.of("Made" + c);
    MethodTypeDesc type = MethodTypeDesc.of(CD_int, CD_int);
    return ClassFile.of().build(self, b -> {
      for (int m = 0; m < METHODS; m++) {
        int k = c * METHODS + m;
        b.withMethodBody("m" + m, type, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> {
          x.iload(0).loadConstant(k * 31 + 7).imul().loadConstant(k).ixor();
          // Too long to be copied into its caller.
          for (int i = 0; i < 24; i++) x.loadConstant(k + i * 1001).iadd().iload(0).ixor();
          x.ireturn();
        });
      }
      b.withMethodBody("all", type, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> {
        x.iconst_0();
        for (int m = 0; m < METHODS; m++) x.bipush(31).imul().iload(0).invokestatic(self, "m" + m, type).iadd();
        x.ireturn();
      });
    });
  }
  static int expected(int c, int a) {
    int t = 0;
    for (int m = 0; m < METHODS; m++) { int k = c * METHODS + m, r = a * (k * 31 + 7) ^ k; for (int i = 0; i < 24; i++) r = r + (k + i * 1001) ^ a; t = t * 31 + r; }
    return t;
  }
  static int wrong(MethodHandle[] all, int from) throws Throwable {
    int wrong = 0;
    for (int c = 0; c < all.length; c++) for (int i = 0; i < CALLS; i++) { int r = (int) all[c].invokeExact(from + i); if (i % 64 == 0 && r != expected(c, from + i)) wrong++; }
    return wrong;
  }
  public static void main(String[] args) throws Throwable {
    MethodHandles.Lookup here = MethodHandles.lookup();
    MethodHandle[] all = new MethodHandle[CLASSES];
    for (int c = 0; c < CLASSES; c++) all[c] = here.findStatic(here.defineClass(make(c)), "all", MethodType.methodType(int.class, int.class));
    System.out.println(CLASSES * METHODS + " methods, wrong: " + wrong(all, 1));
    int[] late = new int[3];
    Thread[] threads = new Thread[3];
    for (int t = 0; t < 3; t++) { int n = t; threads[t] = new Thread(() -> { try { late[n] = wrong(all, 1000 * n) + 1; } catch (Throwable e) { e.printStackTrace(); } }); threads[t].start(); }
    for (Thread t : threads) t.join();
    System.out.println("late threads: " + late[0] + " " + late[1] + " " + late[2]);
  }
}
