// release: 27
// timeout: 120
// Monitors as compiled code has them: nested deeper than a frame has room for at first, taken and given back in every order, left locked, given back twice, held by others,
// waited on, and so near to the end of the stack that there is no room for one more.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import java.util.function.*;
import static java.lang.constant.ConstantDescs.*;

public class Locking {
  static final ClassDesc SELF = ClassDesc.of("Unpaired");
  /** static int name(Object a, Object b, int k), from what the code says: a, b: enter; A, B: exit; r: return from here if k is odd; own: a synchronized method. */
  static final String[] BODIES = { "aA", "abBA", "abAB", "aaAA", "aabAbBAB", "a", "ab", "aB", "A", "aAA", "aAaA", "ababABAB", "arA", "abrBA", "aAr", "abAaBA", "aaaaaaaabbbbbbbbAAAAAAAABBBBBBBB" };
  static byte[] make() {
    MethodTypeDesc type = MethodTypeDesc.of(CD_int, CD_Object, CD_Object, CD_int);
    return ClassFile.of().build(SELF, b -> { for (String body : BODIES) for (int own = 0; own < 2; own++) b.withMethodBody("m" + own + body, type, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC | (own == 1 ? ClassFile.ACC_SYNCHRONIZED : 0), x -> {
      x.iload(2);
      for (char c : body.toCharArray()) { switch (c) { case 'a' -> x.aload(0).monitorenter(); case 'b' -> x.aload(1).monitorenter(); case 'A' -> x.aload(0).monitorexit(); case 'B' -> x.aload(1).monitorexit(); default -> { Label l = x.newLabel(); x.iload(2).iconst_1().iand().ifeq(l).iload(2).ireturn().labelBinding(l); } } x.iconst_3().imul().iconst_1().iadd(); }
      x.ireturn(); }); });
  }
  static void unpaired() throws Throwable {
    Class<?> c = MethodHandles.lookup().defineClass(make()); MethodType type = MethodType.methodType(int.class, Object.class, Object.class, int.class);
    for (String body : BODIES) for (int own = 0; own < 2; own++) {
      MethodHandle h = MethodHandles.lookup().findStatic(c, "m" + own + body, type); Map<String, Integer> said = new TreeMap<>();
      for (int i = 0; i < 600; i++) {
        Object a = new Object(), b = i % 3 == 0 ? a : new Object(); if (i % 50 == 7) b = null; String s;
        try { s = "" + (int) h.invokeExact(a, b, i & 1); } catch (RuntimeException e) { s = e.getClass().getSimpleName(); }
        // Whatever was left locked is not any more.
        said.merge(s + (Thread.holdsLock(a) || b != null && Thread.holdsLock(b) || Thread.holdsLock(c) ? " held" : ""), 1, Integer::sum);
      }
      System.out.println((own == 1 ? "synchronized " : "") + body + " " + said);
    }
  }
  static int count; static long total;
  static synchronized void add(int n) { count += n; }
  synchronized int twice(int n) { return n == 0 ? count & 0 : 1 + twice(n - 1); }
  static int inside(Object[] o, int k) { synchronized (o[k % 3]) { synchronized (o[(k + 1) % 3]) { synchronized (o[(k + 2) % 3]) { synchronized (o[k % 3]) { if (k % 7 == 0) throw new IllegalStateException(); total += k; return k; } } } } }
  static synchronized int thrower(int k) { if (k % 5 == 0) throw new IllegalArgumentException(); return k; }
  static void contended() throws Exception {
    Object[] o = { new Object(), new Object(), new Object() }; Object all = new Object(); int[] sums = new int[1]; Locking own = new Locking(); Thread[] threads = new Thread[4]; long[] each = new long[4];
    for (int t = 0; t < 4; t++) { int id = t; threads[t] = new Thread(() -> { for (int i = 1; i <= 4000; i++) { add(1); synchronized (all) { sums[0]++; try { inside(o, i); } catch (IllegalStateException e) { each[id]++; } } each[id] += own.twice(i % 5); try { each[id] += thrower(i); } catch (IllegalArgumentException e) { each[id]--; } } }); threads[t].start(); }
    for (Thread t : threads) t.join(); System.out.println("contended " + count + " " + sums[0] + " " + total + " " + Arrays.toString(each) + " " + Thread.holdsLock(Locking.class));
    // A lock that others wait on, by turns.
    int[] turn = { 0 }; long[] rounds = new long[3]; Thread[] ring = new Thread[3];
    for (int t = 0; t < 3; t++) { int id = t; ring[t] = new Thread(() -> { for (int i = 0; i < 400; i++) synchronized (turn) { while (turn[0] % 3 != id) try { turn.wait(); } catch (InterruptedException e) { return; } rounds[id] = rounds[id] * 31 + turn[0]++; turn.notifyAll(); } }); ring[t].start(); }
    for (Thread t : ring) t.join(); System.out.println("by turns " + turn[0] + " " + Arrays.toString(rounds));
  }
  /** Each call takes more monitors than its frame had room for: the stack ends in all sorts of places. */
  static int depth;
  static int down(Object a, int n) { depth = n; synchronized (a) { synchronized (a) { synchronized (a) { synchronized (a) { synchronized (a) { synchronized (a) { synchronized (a) { synchronized (a) { synchronized (a) { synchronized (a) { synchronized (a) { synchronized (a) { return down(a, n + 1) + 1; } } } } } } } } } } } } }
  static int wide(Object a, int n) { long x = n, y = x * 3, z = y ^ 5; synchronized (a) { int r = wide(a, n + 1); return (int) (x + y + z) + r; } }
  static void deep() throws Exception {
    int[] ended = new int[1];
    for (int size = 256; size < 1100; size += 37) { Thread t = new Thread(null, () -> { Object a = new Object(); for (int i = 0; i < 6; i++) { try { if (i % 2 == 0) down(a, i); else wide(a, i); } catch (StackOverflowError e) { ended[0]++; } if (Thread.holdsLock(a)) System.out.println("still held"); } }, "deep", size * 1024L); t.start(); t.join(); }
    System.out.println("ended " + ended[0]);
  }
  public static void main(String[] args) throws Throwable { unpaired(); contended(); deep(); }
}
