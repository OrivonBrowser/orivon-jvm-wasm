// release: 27
// vm: --enable-preview
// timeout: 180
// Virtual threads: many at once, many in a row, pinned, interrupted; scoped values; structured scopes (by reflection: a preview in 27); a server with one for each request.
import java.lang.reflect.*;
import java.net.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.function.*;
import java.util.stream.*;

public class VirtualEdges {
  static void say(String s) { System.out.println(s); }
  static final ScopedValue<String> USER = ScopedValue.newInstance(); static final ScopedValue<Integer> LEVEL = ScopedValue.newInstance();
  static Object call(Object on, Class<?> in, String name, Class<?>[] types, Object... args) throws Throwable { try { Method m = in.getMethod(name, types); return m.invoke(on, args); } catch (InvocationTargetException e) { throw e.getCause(); } }

  public static void main(String[] a) throws Throwable {
    // 400 at once, each of which has to be there for all to go on.
    { CyclicBarrier all = new CyclicBarrier(401); LongAdder n = new LongAdder(); List<Thread> ts = new ArrayList<>(); for (int i = 0; i < 400; i++) ts.add(Thread.startVirtualThread(() -> { try { all.await(); n.increment(); all.await(); } catch (Exception e) { say("" + e); } })); all.await(100, TimeUnit.SECONDS); all.await(100, TimeUnit.SECONDS); for (Thread t : ts) t.join(); say("at once " + n); }
    // 20,000 in a row, in three ways.
    { long[] s = {0}; for (int i = 0; i < 10_000; i++) { int k = i; Thread t = Thread.ofVirtual().start(() -> s[0] += k); t.join(); } say("in a row " + s[0]);
      try (var e = Executors.newVirtualThreadPerTaskExecutor()) { long sum = 0; for (int i = 0; i < 5_000; i++) { int k = i; sum += e.submit(() -> k * 2L).get(); } say("one by one " + sum); }
      Semaphore few = new Semaphore(100); LongAdder n = new LongAdder(); try (var e = Executors.newVirtualThreadPerTaskExecutor()) { for (int i = 0; i < 5_000; i++) { few.acquire(); e.execute(() -> { try { n.increment(); } finally { few.release(); } }); } } say("a hundred at a time " + n); }
    // Pinned: in synchronized, in a native's callback, in a class initialiser.
    { Object o = new Object(); int[] n = {0}; List<Thread> ts = new ArrayList<>(); for (int i = 0; i < 60; i++) ts.add(Thread.startVirtualThread(() -> { synchronized (o) { try { Thread.sleep(2); } catch (InterruptedException e) { } n[0]++; } })); for (Thread t : ts) t.join(); say("pinned " + n[0]);
      ts.clear(); for (int i = 0; i < 20; i++) ts.add(Thread.startVirtualThread(() -> n[0] += Slow.value)); for (Thread t : ts) t.join(); say("initialised once " + Slow.times); }
    // Interrupted in each kind of waiting.
    { Object o = new Object(); ReentrantLock l = new ReentrantLock(); l.lock(); interface W { void run() throws Exception; } Map<String, W> waits = new TreeMap<>(Map.of("sleep", () -> Thread.sleep(60_000), "wait", () -> { synchronized (o) { o.wait(); } }, "take", () -> new SynchronousQueue<>().take(), "lock", l::lockInterruptibly, "join", () -> new Thread(() -> { }) { { setDaemon(true); } public void run() { LockSupport.parkNanos(5_000_000_000L); } }.join(), "latch", () -> new CountDownLatch(1).await(), "park", () -> { LockSupport.park(); if (!Thread.interrupted()) throw new IllegalStateException(); throw new InterruptedException(); }));
      waits.remove("join"); for (var w : waits.entrySet()) { String[] r = {"?"}; Thread t = Thread.ofVirtual().name("w").start(() -> { try { w.getValue().run(); r[0] = "came back"; } catch (InterruptedException e) { r[0] = "interrupted, flag " + Thread.currentThread().isInterrupted(); } catch (Exception e) { r[0] = "" + e; } }); while (t.getState() != Thread.State.WAITING && t.getState() != Thread.State.TIMED_WAITING) Thread.sleep(1); t.interrupt(); t.join(); say(w.getKey() + " " + r[0] + " " + t.getState()); } }
    // What a virtual thread says of itself.
    { Thread t = Thread.ofVirtual().name("v-", 5).unstarted(() -> { }); say(t.isVirtual() + " " + t.isDaemon() + " " + t.getPriority() + " " + t.getName() + " " + t.getThreadGroup().getName() + " " + t.getState()); t.setPriority(10); say("" + t.getPriority()); try { t.setDaemon(false); } catch (IllegalArgumentException e) { say("daemon always"); } t.start(); t.join(); say(t.getState() + " " + t.isAlive() + " " + t.join(Duration.ofMillis(1))); try { t.start(); } catch (IllegalThreadStateException e) { say("once"); }
      Thread u = Thread.ofVirtual().uncaughtExceptionHandler((x, e) -> say("handler " + x.isVirtual() + " " + e.getMessage())).start(() -> { throw new RuntimeException("out"); }); u.join(); say("trace " + Arrays.stream(traceOf()).map(StackTraceElement::getMethodName).filter(m -> m.equals("inner") || m.equals("outer")).toList()); }
    // Scoped values.
    ScopedValue.where(USER, "ann").where(LEVEL, 1).run(() -> { say(USER.get() + LEVEL.get()); ScopedValue.where(LEVEL, 2).run(() -> say(USER.get() + LEVEL.get())); say(USER.get() + LEVEL.get()); try { Thread.startVirtualThread(() -> say("in another " + USER.isBound())).join(); } catch (InterruptedException e) { } });
    say("bound " + USER.isBound() + " " + USER.orElse("nobody")); try { USER.get(); } catch (NoSuchElementException e) { say("not bound"); }
    int deep = ScopedValue.where(LEVEL, 0).call(() -> nest(500)); say("nested " + deep);
    // Structured scopes.
    Class<?> sts = Class.forName("java.util.concurrent.StructuredTaskScope"), sub = Class.forName("java.util.concurrent.StructuredTaskScope$Subtask");
    ScopedValue.where(USER, "bob").call(() -> { try { Object s = call(null, sts, "open", new Class<?>[0]); List<Object> subs = new ArrayList<>(); for (int i = 0; i < 100; i++) { int k = i; subs.add(call(s, sts, "fork", new Class<?>[] {Callable.class}, (Callable<Object>) () -> USER.get().length() + k)); } call(s, sts, "join", new Class<?>[0]); int sum = 0; for (Object x : subs) sum += (Integer) call(x, sub, "get", new Class<?>[0]); call(s, sts, "close", new Class<?>[0]); say("scope " + sum); } catch (Throwable e) { say("scope " + e); } return 0; });
    { Object s = call(null, sts, "open", new Class<?>[0]); AtomicBoolean cut = new AtomicBoolean(); Object slow = call(s, sts, "fork", new Class<?>[] {Callable.class}, (Callable<Object>) () -> { try { Thread.sleep(60_000); } catch (InterruptedException e) { cut.set(true); } return 1; }); call(s, sts, "fork", new Class<?>[] {Callable.class}, (Callable<Object>) () -> { Thread.sleep(50); throw new IOException("one fails"); });
      try { call(s, sts, "join", new Class<?>[0]); say("no failure"); } catch (Throwable e) { say("fails with " + e.getCause()); } call(s, sts, "close", new Class<?>[0]); say("the other was interrupted " + cut + " " + call(slow, sub, "state", new Class<?>[0])); }
    // A server that begins one for each request.
    try (ServerSocket ss = new ServerSocket(0, 500, InetAddress.getLoopbackAddress()); var e = Executors.newVirtualThreadPerTaskExecutor()) {
      Thread acc = new Thread(() -> { try { while (true) { Socket c = ss.accept(); e.execute(() -> { try (c) { var in = new BufferedReader(new InputStreamReader(c.getInputStream())); String l; while ((l = in.readLine()) != null) c.getOutputStream().write((l.toUpperCase() + "\n").getBytes()); } catch (IOException x) { say("" + x); } }); } } catch (IOException x) { } }); acc.setDaemon(true); acc.start();
      List<Socket> cs = new ArrayList<>(); for (int i = 0; i < 150; i++) cs.add(new Socket(ss.getInetAddress(), ss.getLocalPort())); int ok = 0;
      for (int r = 0; r < 3; r++) { for (int i = 0; i < cs.size(); i++) cs.get(i).getOutputStream().write(("r" + r + "c" + i + "\n").getBytes()); for (int i = 0; i < cs.size(); i++) { StringBuilder b = new StringBuilder(); int c; while ((c = cs.get(i).getInputStream().read()) != '\n') b.append((char) c); if (b.toString().equals("R" + r + "C" + i)) ok++; } } for (Socket c : cs) c.close(); say("answers " + ok); }
    System.exit(0);
  }
  static int nest(int n) throws Exception { return n == 0 ? LEVEL.get() : ScopedValue.where(LEVEL, LEVEL.get() + 1).call(() -> nest(n - 1)); }
  static StackTraceElement[] traceOf() throws Exception { CountDownLatch in = new CountDownLatch(1); Thread t = Thread.startVirtualThread(() -> outer(in)); in.await(); while (t.getState() != Thread.State.WAITING) Thread.sleep(1); StackTraceElement[] s = t.getStackTrace(); LockSupport.unpark(t); t.interrupt(); t.join(); return s; }
  static void outer(CountDownLatch in) { inner(in); }
  static void inner(CountDownLatch in) { in.countDown(); LockSupport.park(); }
  static class Slow { static int times = 0, value; static { try { Thread.sleep(100); } catch (InterruptedException e) { } times++; value = 1; } }
}
