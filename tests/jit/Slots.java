// release: 27
// timeout: 240
// args: 60000
// Methods made and dropped by eight threads at once, more of them than compiled ones have places: the places of those that are gone are used again, and no thread may run
// there what was there before. Others come late to it: threads that slept in Java, in a lock and in a native while thousands went and came call the ones that are there now.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static java.lang.constant.ConstantDescs.*;

public class Slots {
  public interface All { int all(int x, int times); }
  static final int EACH = 25, THREADS = 8;
  static final MethodTypeDesc III = MethodTypeDesc.of(CD_int, CD_int, CD_int);
  static final class Own extends ClassLoader { Own() { super(Slots.class.getClassLoader()); } Class<?> of(byte[] b) { return defineClass(null, b, 0, b.length); } }
  record Made(All code, int seed) {
    boolean right(int x, int times) { return code.all(x, times) == expected(seed, x, times); }
  }
  static int one(int k, int a, int b) { int v = a * (k | 1) ^ b; return (k & 1) == 0 ? v + k : v - a; }
  static int expected(int seed, int x, int times) { int s = 0; for (int j = 0; j < times; j++) for (int i = 0; i < EACH; i++) s = s * 31 + one(seed * EACH + i, j, x); return s; }
  static Made make(int seed) throws Exception {
    ClassDesc self = ClassDesc.of("Gen");
    byte[] b = ClassFile.of().build(self, c -> { c.withFlags(ClassFile.ACC_PUBLIC).withInterfaceSymbols(ClassDesc.of("Slots$All"))
      .withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_());
      for (int i = 0; i < EACH; i++) { int k = seed * EACH + i;
        // Some 80 bytes: too much to be copied into its caller.
        c.withMethodBody("m" + i, III, ClassFile.ACC_STATIC, x -> { x.iload(0).loadConstant(k | 1).imul().iload(1).ixor(); if ((k & 1) == 0) x.loadConstant(k).iadd(); else x.iload(0).isub(); x.istore(0); for (int n = 0; n < 12; n++) x.iinc(0, 1).iinc(0, -1); x.iload(0).ireturn(); }); }
      c.withMethodBody("all", III, ClassFile.ACC_PUBLIC, x -> { x.iconst_0().istore(3).iconst_0().istore(4);
        Label top = x.newLabel(), end = x.newLabel(); x.labelBinding(top).iload(4).iload(2).if_icmpge(end);
        for (int i = 0; i < EACH; i++) x.iload(3).bipush(31).imul().iload(4).iload(1).invokestatic(self, "m" + i, III).iadd().istore(3);
        x.iinc(4, 1).goto_(top).labelBinding(end).iload(3).ireturn(); }); });
    return new Made((All) new Own().of(b).getDeclaredConstructor().newInstance(), seed);
  }
  static final AtomicInteger wrong = new AtomicInteger(), made = new AtomicInteger(), late = new AtomicInteger();
  static final AtomicReferenceArray<Made> live = new AtomicReferenceArray<>(THREADS * 6);
  static volatile boolean over;
  interface Wait { void now() throws Exception; }
  /** Sleeps in one way, then calls whatever is there. */
  static Thread late(Wait how) { Thread t = new Thread(() -> { try { while (!over) { how.now(); for (int i = 0; i < live.length(); i++) { Made m = live.get(i); if (m != null && !m.right(i, 40)) wrong.incrementAndGet(); } late.incrementAndGet(); } } catch (Throwable e) { e.printStackTrace(); wrong.incrementAndGet(); } }); t.start(); return t; }
  static long timed(int seed) throws Exception { Made m = make(seed); m.right(1, 1000); long best = Long.MAX_VALUE; for (int i = 0; i < 20; i++) { long t = System.nanoTime(); sink += m.code.all(i, 1000); best = Math.min(best, System.nanoTime() - t); } return best; }
  static volatile int sink;
  public static void main(String[] a) throws Exception {
    int classes = Integer.parseInt(a[0]) / EACH; timed(-1); long first = timed(-2); List<Thread> all = new ArrayList<>(), slow = new ArrayList<>(); AtomicInteger next = new AtomicInteger();
    for (int t = 0; t < THREADS; t++) { int id = t; Thread th = new Thread(() -> { try {
      for (int seed; (seed = next.getAndIncrement()) < classes; ) {
        Made m = make(seed); if (!m.right(7, 260)) wrong.incrementAndGet(); made.addAndGet(EACH);
        live.set(id * 6 + seed % 6, m); Made other = live.get((seed * 7 + id) % live.length()); if (other != null && !other.right(3, 30)) wrong.incrementAndGet();
      } } catch (Throwable e) { e.printStackTrace(); wrong.incrementAndGet(); } }); th.start(); all.add(th); }
    slow.add(late(() -> Thread.sleep(700))); slow.add(late(() -> { synchronized (live) { live.wait(1500); } })); slow.add(late(() -> { long end = System.nanoTime() + 300_000_000L; while (System.nanoTime() < end) sink++; }));
    ServerSocket server = new ServerSocket(0, 5, InetAddress.getLoopbackAddress()); server.setSoTimeout(2500);
    slow.add(late(() -> { try { server.accept(); } catch (SocketTimeoutException e) { } }));
    for (Thread t : all) t.join(); over = true; for (Thread t : slow) t.join();
    for (int i = 0; i < live.length(); i++) live.set(i, null);
    for (int i = 0; i < 4; i++) { System.gc(); Thread.sleep(20); timed(-3 - i); }
    long last = timed(-9), again = timed(-10);
    System.out.println("made " + made + ", wrong " + wrong + ", late ones came " + (late.get() > 8) + ", new code is as fast as at the start " + (Math.min(last, again) < 4 * first));
    if (a.length > 1) System.out.println("~" + first + " " + last + " " + again + " ns, late " + late);
  }
}
