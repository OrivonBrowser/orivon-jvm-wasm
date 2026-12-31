// release: 27
// timeout: 240
// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:WasmJITCallThreshold=2 -Xmx500m
// More hot methods than the compiler has places for (48,000): what comes after is interpreted, and all that was made goes on working, in this thread and in ones that come late.
// The methods are called by threads that end soon: such a one compiles a method and does not install it, which keeps this from being a test of the engine's memory.
import java.io.*;
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

public class Full {
  static final int CLASSES = 520, METHODS = 100; static final MethodTypeDesc II = MethodTypeDesc.of(CD_int, CD_int);
  /** Methods m0 to m99, one that calls each of them three times, and one that calls a few many times. */
  static byte[] make(int c) {
    ClassDesc self = ClassDesc.of("Made" + c);
    return ClassFile.of().build(self, b -> {
      for (int m = 0; m < METHODS; m++) { int k = c * METHODS + m; b.withMethodBody("m" + m, II, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> { x.iload(0).loadConstant(k | 1).imul().loadConstant(k).ixor(); for (int i = 0; i < 80; i++) x.nop(); x.ireturn(); }); }
      b.withMethodBody("all", II, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> { x.iconst_0(); for (int m = 0; m < METHODS; m++) for (int i = 0; i < 3; i++) x.bipush(31).imul().iload(0).invokestatic(self, "m" + m, II).iadd(); x.ireturn(); });
      b.withMethodBody("few", II, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> { x.iconst_0(); for (int m = 0; m < 5; m++) x.bipush(31).imul().iload(0).invokestatic(self, "m" + m * 19, II).iadd(); x.ireturn(); });
    });
  }
  static int one(int c, int m, int a) { int k = c * METHODS + m; return a * (k | 1) ^ k; }
  static int all(int c, int a) { int t = 0; for (int m = 0; m < METHODS; m++) for (int i = 0; i < 3; i++) t = t * 31 + one(c, m, a); return t; }
  static int few(int c, int a) { int t = 0; for (int m = 0; m < 5; m++) t = t * 31 + one(c, m * 19, a); return t; }
  static class Later { int n; Later next; int step(int k) { n += k; return next == null ? n : next.n ^ n; } static int unready(int k) { return k < 60000 ? k : Never.get(k); } }
  static class Never { static int get(int k) { return k * 3; } }
  /** A child does the work: what it writes, on either stream, is read here. Ours says once that there is no place; desktop Java has no such limit, and no compiler of ours can be on there. */
  static void run() throws Exception {
    Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-XX:+IgnoreUnrecognizedVMOptions", "-XX:WasmJITCallThreshold=2", "-Xmx500m", "-cp", System.getProperty("java.class.path"), "Full", "fill").redirectErrorStream(true).start();
    int told = 0;
    try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
      for (String l; (l = in.readLine()) != null;) if (l.contains("there is no place for more")) told++; else if (!l.startsWith("NOTE") && !l.startsWith("orivon: ")) System.out.println(l);
    }
    boolean compiles; try { compiles = java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class).getVMOption("UseWasmJIT").getValue().equals("true"); } catch (IllegalArgumentException e) { compiles = false; }
    System.out.println("told as it should be: " + (told == (compiles ? 1 : 0)));
    System.out.println("ended with " + p.waitFor());
  }
  public static void main(String[] args) throws Throwable {
    if (args.length == 0) { run(); return; }
    MethodHandles.Lookup here = MethodHandles.lookup(); MethodHandle[] all = new MethodHandle[CLASSES], few = new MethodHandle[CLASSES]; MethodType type = MethodType.methodType(int.class, int.class); int[] wrong = new int[1];
    // Code of before, which is asked to be made again once there is no place any more.
    int early = 0; for (int i = 0; i < 30000; i++) early += Later.unready(i);
    for (int c = 0; c < CLASSES; c++) { Class<?> k = here.defineClass(make(c)); all[c] = here.findStatic(k, "all", type); few[c] = here.findStatic(k, "few", type); }
    for (int c = 0; c < CLASSES; c += 20) { int from = c; Thread t = new Thread(() -> { try { for (int i = from; i < from + 20; i++) if ((int) all[i].invokeExact(i) != all(i, i)) wrong[0]++; } catch (Throwable e) { e.printStackTrace(); } }); t.start(); t.join(); }
    // Only after a safepoint is it sure that no place gets free, which is told once.
    System.gc(); System.gc(); System.out.println("each: " + wrong[0]);
    // The first ones have places, the last have none.
    for (int c = 0; c < CLASSES; c += c < 10 || c > CLASSES - 40 ? 1 : 37) for (int i = 0; i < 600; i++) if ((int) few[c].invokeExact(i) != few(c, i)) wrong[0]++;
    System.out.println("some, often: " + wrong[0]);
    Later a = new Later(), b = new Later(); b.next = a; long sum = 0; for (int i = 0; i < 200000; i++) sum = sum * 31 + a.step(i) + b.step(i); System.out.println("new ones: " + sum);
    for (int i = 59000; i < 90000; i++) early += Later.unready(i); System.out.println("made again: " + early);
    Thread[] late = new Thread[2]; int[] said = new int[2]; for (int t = 0; t < 2; t++) { int n = t; late[t] = new Thread(() -> { try { for (int c = n; c < CLASSES; c += 13) for (int i = 0; i < 1500; i++) if ((int) few[c].invokeExact(i) != few(c, i)) said[n]++; } catch (Throwable e) { said[n] = -1; e.printStackTrace(); } }); late[t].start(); }
    for (Thread t : late) t.join(); System.out.println("late: " + Arrays.toString(said));
  }
}
