// release: 27
// timeout: 120
// Monitors where fast ways end: deep, thrown out of, unpaired, inflated, taken by the interpreter and left by compiled code and the reverse.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static java.lang.constant.ConstantDescs.*;

public class MonitorCases {
  interface Body { void run() throws Throwable; }
  static void say(String s) { System.out.println(s); }
  static String name(Body b) { try { b.run(); return "nothing"; } catch (Throwable t) { return t.getClass().getSimpleName(); } }
  static Thread start(Body b) { Thread t = new Thread(() -> { try { b.run(); } catch (Throwable e) { say("in a thread: " + e); } }); t.start(); return t; }
  static boolean free(Object o) throws Exception { boolean[] got = {false}; Thread t = start(() -> { synchronized (o) { got[0] = true; } }); t.join(5000); return got[0]; }
  static void big(Body b) throws Exception { big(512, b); }
  static void big(int mb, Body b) throws Exception { Thread t = new Thread(null, () -> { try { b.run(); } catch (Throwable e) { say("in a big thread: " + e); } }, "big", (long) mb << 20); t.start(); t.join(); }

  // ---- depth
  static int deepest;
  static synchronized int deep(int n) { if (n == 0) { deepest++; return 0; } return 1 + deep(n - 1); }
  static int block(Object o, int n) { if (n == 0) return 0; synchronized (o) { return 1 + block(o, n - 1); } }

  // ---- throwing
  static synchronized void throwsStatic(int i) { if (i >= 0) throw new IllegalStateException("s" + i); }
  synchronized int throwsLater(int i) { int[] a = new int[4]; return a[i & 7]; }
  synchronized Object throwsNull(Object o) { return o.toString(); }
  synchronized int divides(int a, int b) { return a / b; }
  int throwsInBlock(Object o, int i) { synchronized (o) { synchronized (this) { if ((i & 1) == 0) throw new IllegalArgumentException(); return i; } } }

  // ---- the two kinds of code
  static class Rare { static int n; Rare() { n++; } }
  static class Rarer { static int n; Rarer() { n++; } }
  /** Taken by the interpreter, left by compiled code: the loop is compiled while it runs. */
  static long takenInterpreted(Object o, int n) { long s = 0; synchronized (o) { for (int i = 0; i < n; i++) s += i ^ (s >>> 3); if (!Thread.holdsLock(o)) s = -1; } return s; }
  /** Taken by compiled code, which meets what it has never met and leaves the rest to the interpreter. */
  static int takenCompiled(Object o, int i, int last) { int r = i; synchronized (o) { if (i == last) { new Rare(); r++; } if (i == last - 1) { Object x = new Rarer[2]; r += ((Object[]) x).length; } } return r; }

  static MethodHandle unpaired(String name, java.util.function.Consumer<CodeBuilder> body, int flags) throws Throwable {
    ClassDesc self = ClassDesc.of("Unpaired");
    byte[] b = ClassFile.of().build(self, c -> c.withMethodBody(name, MethodTypeDesc.of(CD_void, CD_Object, CD_int), ClassFile.ACC_STATIC | ClassFile.ACC_PUBLIC | flags, body));
    Class<?> k = MethodHandles.lookup().defineHiddenClass(b, true).lookupClass();
    last = k;
    return MethodHandles.lookup().findStatic(k, name, MethodType.methodType(void.class, Object.class, int.class));
  }
  static Class<?> last;
  static void loop(CodeBuilder b, int slot, java.util.function.Consumer<CodeBuilder> body) {
    Label top = b.newLabel(), end = b.newLabel();
    b.iload(1).istore(slot).labelBinding(top).iload(slot).ifle(end); body.accept(b); b.iinc(slot, -1).goto_(top).labelBinding(end);
  }

  public static void main(String[] args) throws Throwable {
    // Depth.
    big(() -> { for (int i = 0; i < 3; i++) say("synchronized method " + deep(100_000)); say("free " + free(MonitorCases.class)); });
    big(() -> { Object o = new Object(); for (int i = 0; i < 3; i++) say("block " + block(o, 100_000)); say("free " + free(o)); });
    big(() -> { Object o = new Object(); o.hashCode(); Thread[] w = {null};
      synchronized (o) { w[0] = start(() -> { synchronized (o) { say("then the other one"); } }); Thread.sleep(50); say("contended block " + block(o, 100_000)); }
      w[0].join(); });

    // Unpaired, as only bytecode can say it.
    MethodHandle many = unpaired("many", b -> { loop(b, 2, c -> c.aload(0).monitorenter()); loop(b, 2, c -> c.aload(0).monitorexit()); b.return_(); }, 0);
    big(() -> { Object o = new Object(); for (int i = 0; i < 20; i++) many.invoke(o, 500); many.invoke(o, 8_000); say("a frame with 8,000 free " + free(o)); });
    MethodHandle keeps = unpaired("keeps", b -> b.aload(0).monitorenter().return_(), 0);
    MethodHandle twice = unpaired("twice", b -> b.aload(0).monitorenter().aload(0).monitorexit().aload(0).monitorexit().return_(), 0);
    MethodHandle never = unpaired("never", b -> b.aload(0).monitorexit().return_(), 0);
    TreeMap<String, Integer> seen = new TreeMap<>(); Object u = new Object();
    for (int i = 0; i < 3000; i++) {
      seen.merge("keeps " + name(() -> keeps.invoke(u, 0)) + Thread.holdsLock(u), 1, Integer::sum);
      seen.merge("twice " + name(() -> twice.invoke(u, 0)) + Thread.holdsLock(u), 1, Integer::sum);
      seen.merge("never " + name(() -> never.invoke(u, 0)) + Thread.holdsLock(u), 1, Integer::sum);
    }
    synchronized (u) { for (int i = 0; i < 100; i++) seen.merge("held twice " + name(() -> twice.invoke(u, 0)) + Thread.holdsLock(u), 1, Integer::sum); }
    say(seen + " free " + free(u));
    MethodHandle own = unpaired("own", b -> b.aload(0).monitorexit().return_(), ClassFile.ACC_SYNCHRONIZED);
    Class<?> ownClass = last; seen.clear();
    for (int i = 0; i < 3000; i++) seen.merge("own " + name(() -> own.invoke(ownClass, 0)) + Thread.holdsLock(ownClass), 1, Integer::sum);
    say(seen + " free " + free(ownClass));
    seen.clear();

    // Not the owner, and null.
    Object x = new Object();
    for (int i = 0; i < 2000; i++) {
      seen.merge("notify " + name(x::notify), 1, Integer::sum); seen.merge("notifyAll " + name(x::notifyAll), 1, Integer::sum); seen.merge("wait " + name(() -> x.wait(1)), 1, Integer::sum);
      seen.merge("null " + name(() -> { Object n = null; synchronized (n) { say("in null"); } }), 1, Integer::sum);
    }
    say(seen.toString()); seen.clear();
    synchronized (x) { Thread t = start(() -> say("of another: " + name(x::notify) + " " + name(() -> x.wait(5)) + " " + Thread.holdsLock(x))); t.join(); }
    say(name(() -> { synchronized (x) { x.wait(-1); } }) + " " + name(() -> { synchronized (x) { x.wait(1, 1_000_000); } }) + " " + name(() -> { synchronized (x) { x.wait(1, 999_999); } }));

    // Out by an exception.
    MonitorCases m = new MonitorCases(); Object o2 = new Object(); TreeMap<String, Integer> out = new TreeMap<>();
    for (int i = 0; i < 4000; i++) { int k = i;
      for (Body b : new Body[] { () -> throwsStatic(k), () -> m.throwsLater(k), () -> m.throwsNull(k % 2 == 0 ? null : "x"), () -> m.divides(1, k % 3), () -> m.throwsInBlock(o2, k) }) out.merge(name(b), 1, Integer::sum);
      if (Thread.holdsLock(m) || Thread.holdsLock(o2) || Thread.holdsLock(MonitorCases.class)) { say("still held at " + i); break; }
    }
    say(out + " free " + free(m) + free(o2) + free(MonitorCases.class));
    big(16, () -> { int[] n = {0}; Object o = new Object(); Body[] b = {null}; b[0] = () -> { synchronized (o) { n[0]++; b[0].run(); } }; for (int i = 0; i < 2; i++) say("without end: " + name(b[0]) + " held " + Thread.holdsLock(o)); say("free " + free(o) + " deep " + (n[0] > 5000)); });

    // The two kinds of code.
    Object k = new Object(); long s = 0;
    s += takenInterpreted(k, 300_000); Thread c = start(() -> { for (int i = 0; i < 200_000; i++) synchronized (k) { deepest++; } });
    for (int i = 0; i < 30; i++) s += takenInterpreted(k, 20_000); c.join(); say("one loop " + s + " held " + Thread.holdsLock(k) + " free " + free(k));
    int r = 0; for (int i = 0; i <= 20_000; i++) r += takenCompiled(k, i, 20_000); say("left " + r + " " + Rare.n + " held " + Thread.holdsLock(k) + " free " + free(k));

    // hashCode of what is locked.
    int wrong = 0;
    for (int i = 0; i < 3000; i++) {
      Object h = new Object(); int[] other = {0}; int inside, again;
      synchronized (h) { inside = h.hashCode(); synchronized (h) { again = System.identityHashCode(h); } }
      if (inside != again || h.hashCode() != inside) wrong++;
      if (i % 100 == 0) { Object g = new Object(); Thread t; synchronized (g) { t = start(() -> { other[0] = g.hashCode(); synchronized (g) { if (g.hashCode() != other[0]) other[0] = 0; } }); inside = g.hashCode(); Thread.sleep(1); if (g.hashCode() != inside) wrong++; } t.join(); if (other[0] != inside || g.hashCode() != inside) wrong++; }
    }
    say("hashes that changed " + wrong);

    // One owner for long, then two, then one again.
    Object one = new Object(); int[] n = {0};
    for (int i = 0; i < 1_000_000; i++) synchronized (one) { n[0]++; }
    Thread[] two = new Thread[2]; for (int i = 0; i < 2; i++) two[i] = start(() -> { for (int j = 0; j < 300_000; j++) synchronized (one) { n[0]++; } }); for (Thread t : two) t.join();
    for (int i = 0; i < 1_000_000; i++) synchronized (one) { n[0]++; } say("owners " + n[0]);

    // wait gives up every level and gets them back.
    Object w = new Object(); boolean[] told = {false};
    int levels = level(w, 200, () -> { Thread t = start(() -> { synchronized (w) { told[0] = true; w.notifyAll(); } }); while (!told[0]) w.wait(10_000); t.join(); });
    say("levels " + levels + " told " + told[0] + " held " + Thread.holdsLock(w));

    // Interrupts and waits.
    Thread.currentThread().interrupt(); say(name(() -> { synchronized (w) { w.wait(); } }) + " flag " + Thread.interrupted());
    Thread.currentThread().interrupt(); synchronized (w) { w.notifyAll(); } say("flag stays " + Thread.interrupted());
    AtomicInteger interrupted = new AtomicInteger(), notified = new AtomicInteger(); CountDownLatch in = new CountDownLatch(20); List<Thread> ws = new ArrayList<>(); int[] tokens = {0};
    for (int i = 0; i < 20; i++) ws.add(start(() -> { synchronized (w) { in.countDown(); try { while (tokens[0] == 0) w.wait(); tokens[0]--; notified.incrementAndGet(); } catch (InterruptedException e) { interrupted.incrementAndGet(); if (!Thread.holdsLock(w)) say("woke without the lock"); if (tokens[0] > 0) w.notify(); } } }));
    in.await(); for (int i = 0; i < 20; i += 2) { ws.get(i).interrupt(); synchronized (w) { tokens[0]++; w.notify(); } }
    for (int i = 0; i < 20; i += 2) ws.get(i).join(20);
    synchronized (w) { w.notifyAll(); } for (int i = 0; i < 40 && notified.get() + interrupted.get() < 20; i++) { Thread.sleep(10); if (i > 20) synchronized (w) { tokens[0]++; w.notifyAll(); } }
    for (Thread t : ws) t.join(5000); say("all woke " + (notified.get() + interrupted.get()) + " alive " + ws.stream().filter(Thread::isAlive).count());

    // Counted hand-overs: every item once.
    ArrayDeque<Integer> q = new ArrayDeque<>(); AtomicLong sum = new AtomicLong(); AtomicInteger count = new AtomicInteger(); List<Thread> all = new ArrayList<>();
    for (int i = 0; i < 4; i++) { int me = i; all.add(start(() -> { for (int j = me; j < 20_000; j += 4) synchronized (q) { while (q.size() >= 10) q.wait(j % 3 == 0 ? 5 : 0); q.add(j); q.notifyAll(); } }));
      all.add(start(() -> { for (int j = 0; j < 5_000; j++) synchronized (q) { while (q.isEmpty()) q.wait(j % 5 == 0 ? 3 : 0); sum.addAndGet(q.poll()); count.incrementAndGet(); q.notifyAll(); } })); }
    for (Thread t : all) t.join(); say("handed over " + count + " " + sum + " left " + q.size());
  }
  static int level(Object o, int n, Body b) throws Throwable { synchronized (o) { if (n == 0) { b.run(); return 0; } return 1 + level(o, n - 1, b); } }
}
