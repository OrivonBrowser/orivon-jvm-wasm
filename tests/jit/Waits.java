// release: 27
// timeout: 120
// A thread that waits for some seconds takes the modules of its compiled methods anew, in blocks, a few blocks at a time (WasmJit::before_wait). The code it goes on with has to be the
// same methods', whichever way it waits: a sleep, a wait, a park; with methods that were compiled again, and some whose class is gone.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.concurrent.locks.*;
import static java.lang.constant.ConstantDescs.*;

public class Waits {
  static final MethodTypeDesc II = MethodTypeDesc.of(CD_int, CD_int); static final int METHODS = 100;
  static class Loader extends ClassLoader { Class<?> define(byte[] b) { return defineClass(null, b, 0, b.length); } }
  static byte[] make(int c) {
    ClassDesc self = ClassDesc.of("Made"); return ClassFile.of().build(self, b -> { for (int m = 0; m < METHODS; m++) { int k = c * METHODS + m; b.withMethodBody("m" + m, II, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> { x.iload(0).loadConstant(k | 1).imul().loadConstant(k).ixor(); for (int i = 0; i < 80; i++) x.nop(); x.ireturn(); }); }
      b.withMethodBody("all", II, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> { x.iconst_0(); for (int m = 0; m < METHODS; m++) x.bipush(31).imul().iload(0).invokestatic(self, "m" + m, II).iadd(); x.ireturn(); }); });
  }
  static int expected(int c, int a) { int t = 0; for (int m = 0; m < METHODS; m++) { int k = c * METHODS + m; t = t * 31 + (a * (k | 1) ^ k); } return t; }
  static int wrong(MethodHandle[] all) throws Throwable { int wrong = 0; for (int c = 0; c < all.length; c++) if (all[c] != null) for (int i = 0; i < 260; i++) if ((int) all[c].invokeExact(i) != expected(c, i)) wrong++; return wrong; }
  static void rest(int how, Object lock) throws InterruptedException {
    long end = System.nanoTime() + 5_600_000_000L;  // nothing new for five seconds, and then it waits
    while (System.nanoTime() < end) { if (how == 0) Thread.sleep(400); else if (how == 1) synchronized (lock) { lock.wait(400); } else LockSupport.parkNanos(400_000_000L); }
  }
  public static void main(String[] args) throws Throwable {
    MethodHandle[] all = new MethodHandle[7]; for (int c = 0; c < all.length; c++) all[c] = MethodHandles.lookup().findStatic(new Loader().define(make(c)), "all", MethodType.methodType(int.class, int.class));
    System.out.println("before " + wrong(all)); int[] others = new int[2]; Thread[] t = new Thread[2]; for (int n = 0; n < 2; n++) { int k = n; t[n] = new Thread(() -> { try { others[k] = wrong(all); rest(k + 1, new Object()); others[k] += wrong(all); } catch (Throwable e) { others[k] = -1; } }); t[n].start(); }
    // 700 methods are 21 blocks and more: it takes several waits.
    MethodHandle kept = all[3]; Thread.sleep(300); rest(0, null); System.out.println("after a sleep " + wrong(all)); for (Thread x : t) x.join(); System.out.println("after a wait and a park " + others[0] + " " + others[1]);
    all[3] = null; all[5] = null; kept = null; for (int i = 0; i < 3; i++) System.gc(); rest(0, null); System.out.println("without two " + wrong(all));
    MethodHandle next = MethodHandles.lookup().findStatic(new Loader().define(make(5)), "all", MethodType.methodType(int.class, int.class)); all[5] = next; System.out.println("with another " + wrong(all)); rest(1, new Object()); System.out.println("and again " + wrong(all));
  }
}
