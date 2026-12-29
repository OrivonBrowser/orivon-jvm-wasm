// release: 27
// needs: network
// timeout: 120
// vm: --enable-native-access=ALL-UNNAMED -Xmx300m
// exit: 3
import java.io.*;
import java.lang.foreign.*;
import java.lang.invoke.*;
import java.lang.management.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;
import java.util.function.*;
import java.util.zip.*;

/** Four threads compute and call nothing: whatever another thread asks of the machine comes back all the same. Ends by System.exit beside them. */
public class Calls {
  static volatile boolean busy0, busy1, busy2, busy3;
  static volatile Object kept;
  static volatile double sink;
  interface Call { Object call() throws Throwable; }

  static int mix(int x) { return (x ^ x >>> 7) * 31 + 5; }
  static void compute() {
    Runnable[] work = {
      () -> { int i = 0; while (true) { i++; busy0 = true; } },
      () -> { double d = 1; for (long i = 0; i < Long.MAX_VALUE; i++) { d = d * 1.0000001 + 1e-9; if (d > 2) d = 1; if (i == 1000) busy1 = true; } sink = d; },
      () -> { int[] a = new int[4096]; for (int round = 0; ; round++) { for (int i = 1; i < a.length; i++) a[i] = mix(a[i - 1] + round); if (round == 5) busy2 = true; } },
      () -> { long x = 88172645463325252L; while (x != 0) { x ^= x << 13; x ^= x >>> 7; x ^= x << 17; busy3 = true; } } };
    for (Runnable r : work) { Thread t = new Thread(r); t.setDaemon(true); t.start(); }
    while (!(busy0 && busy1 && busy2 && busy3)) Thread.onSpinWait();
  }

  static volatile String now = "";
  static int count;
  static void ask(String name, Call c) {
    now = name; long t = System.nanoTime(); Object answer;
    try { answer = c.call(); } catch (Throwable e) { answer = e; }
    long ms = (System.nanoTime() - t) / 1_000_000;
    System.out.println(++count + " " + name + ": " + answer);
    System.err.println("time " + name + " " + ms + " ms");
  }

  static Process busyChild(String how) throws IOException { return new ProcessBuilder(java(), "-Xmx64m", "-cp", System.getProperty("java.class.path"), "Calls", "busy", how).redirectError(ProcessBuilder.Redirect.DISCARD).start(); }
  static void child(String how) {
    compute();
    if (how.equals("spin")) Runtime.getRuntime().addShutdownHook(new Thread(() -> { System.out.println("hook"); System.out.flush(); }));
    if (how.equals("timer")) new Timer(true).schedule(new TimerTask() { public void run() { System.exit(6); } }, 200);
    System.out.println("computes"); System.out.flush();
    if (how.equals("leave")) return;
    if (how.equals("halt")) Runtime.getRuntime().halt(5);
    int i = 0; while (true) i++;
  }
  static String java() { return System.getProperty("java.home") + "/bin/java"; }
  static int up(int a, int b) { return a * 100 + b; }
  static int order(MemorySegment a, MemorySegment b) { return Integer.compare(a.get(ValueLayout.JAVA_INT, 0), b.get(ValueLayout.JAVA_INT, 0)); }

  static class Loader extends ClassLoader {
    final byte[] bytes; Loader(byte[] b) { super(null); bytes = b; }
    protected Class<?> findClass(String n) { return defineClass(n, bytes, 0, bytes.length); }
  }
  static class Small { static int two() { return 2; } }
  sealed interface Shape permits Dot, Line {} record Dot(int x) implements Shape {} record Line(int a, int b) implements Shape {}

  public static void main(String[] args) throws Exception {
    if (args.length == 1) { System.out.println("child " + args[0]); return; }
    if (args.length == 2) { child(args[1]); return; }
    Thread watch = new Thread(() -> {
      String last = ""; int same = 0;
      while (true) { LockSupport.parkNanos(1_000_000_000L); String n = now + count; same = n.equals(last) ? same + 1 : 0; last = n;
        if (same == 60) { System.out.println("NEVER CAME BACK: " + now); System.out.flush(); Runtime.getRuntime().halt(9); } }
    });
    watch.setDaemon(true); watch.start();
    Path dir = Files.createTempDirectory("busy");
    compute();
    ask("a thread starts and is joined", () -> { int[] r = new int[1]; Thread t = new Thread(() -> r[0] = 7); t.start(); t.join(); return r[0]; });
    ask("20 threads at once", () -> { CountDownLatch l = new CountDownLatch(20); for (int i = 0; i < 20; i++) new Thread(l::countDown).start(); l.await(); return l.getCount(); });
    ask("a pool", () -> { try (ExecutorService e = Executors.newFixedThreadPool(3)) { int s = 0; for (var f : e.invokeAll(Collections.<Callable<Integer>>nCopies(30, () -> 2))) s += f.get(); return s; } });
    ask("virtual threads", () -> { try (ExecutorService e = Executors.newVirtualThreadPerTaskExecutor()) { int s = 0; List<Future<Integer>> l = new ArrayList<>(); for (int i = 0; i < 50; i++) l.add(e.submit(() -> { Thread.sleep(1); return 1; })); for (var f : l) s += f.get(); return s; } });
    ask("a parallel stream", () -> java.util.stream.IntStream.range(0, 1000).parallel().sum());
    ask("sleep", () -> { Thread.sleep(20); return "slept"; });
    ask("wait and notify", () -> { Object o = new Object(); boolean[] b = new boolean[1]; Thread t = new Thread(() -> { synchronized (o) { b[0] = true; o.notifyAll(); } }); synchronized (o) { t.start(); while (!b[0]) o.wait(); } return b[0]; });
    ask("a timed park and an unpark", () -> { Thread me = Thread.currentThread(); LockSupport.parkNanos(1_000_000); new Thread(() -> LockSupport.unpark(me)).start(); LockSupport.parkNanos(10_000_000_000L); return "went on"; });
    ask("interrupt of a sleeper", () -> { String[] r = new String[1]; Thread t = new Thread(() -> { try { Thread.sleep(100_000); } catch (InterruptedException e) { r[0] = "interrupted"; } }); t.start(); Thread.sleep(20); t.interrupt(); t.join(); return r[0]; });
    ask("a timer", () -> { CountDownLatch l = new CountDownLatch(3); Timer t = new Timer(true); t.schedule(new TimerTask() { public void run() { l.countDown(); } }, 1, 2); l.await(); t.cancel(); return "ticked"; });
    ask("a collection", () -> { System.gc(); return "collected"; });
    ask("collections by allocation", () -> { long s = 0; for (int i = 0; i < 400; i++) { byte[] b = new byte[1 << 20]; kept = b; s += b.length; } return s >> 20; });
    ask("a reference is cleared", () -> { ReferenceProbe p = new ReferenceProbe(); return p.probe(); });
    ask("a cleaner runs", () -> { CountDownLatch l = new CountDownLatch(1); java.lang.ref.Cleaner c = java.lang.ref.Cleaner.create(); make(c, l); while (!l.await(20, TimeUnit.MILLISECONDS)) System.gc(); return "cleaned"; });
    ask("direct buffers, 96 MB", () -> { List<ByteBuffer> l = new ArrayList<>(); for (int i = 0; i < 12; i++) { ByteBuffer b = ByteBuffer.allocateDirect(8 << 20); b.put(8_000_000, (byte) i); l.add(b); } int s = 0; for (ByteBuffer b : l) s += b.get(8_000_000); return s; });
    ask("memory of an arena, 128 MB", () -> { try (Arena a = Arena.ofConfined()) { MemorySegment m = a.allocate(128L << 20); m.set(ValueLayout.JAVA_INT, 100L << 20, 5); return m.get(ValueLayout.JAVA_INT, 100L << 20); } });
    ask("a file mapped", () -> { Path f = dir.resolve("mapped"); try (FileChannel c = FileChannel.open(f, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE)) { MappedByteBuffer m = c.map(FileChannel.MapMode.READ_WRITE, 0, 1 << 20); m.put(5, (byte) 9); m.force(); } return Files.readAllBytes(f)[5]; });
    ask("files", () -> { Path f = dir.resolve("a"); Files.writeString(f, "text"); Files.move(f, dir.resolve("b")); String s = Files.readString(dir.resolve("b")); Files.delete(dir.resolve("b")); return s + Files.exists(f); });
    ask("a folder is watched", () -> { try (WatchService w = dir.getFileSystem().newWatchService()) { dir.register(w, StandardWatchEventKinds.ENTRY_CREATE); Files.writeString(dir.resolve("new"), "x"); WatchKey k = w.poll(20, TimeUnit.SECONDS); return k == null ? "nothing" : k.pollEvents().get(0).context(); } });
    ask("a socket pair", () -> { try (ServerSocket s = new ServerSocket(0, 5, InetAddress.getLoopbackAddress()); Socket a = new Socket(s.getInetAddress(), s.getLocalPort()); Socket b = s.accept()) { a.getOutputStream().write(42); return b.getInputStream().read(); } });
    ask("a selector", () -> { try (Selector sel = Selector.open(); ServerSocketChannel s = ServerSocketChannel.open()) { s.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0)); s.configureBlocking(false); s.register(sel, SelectionKey.OP_ACCEPT); try (SocketChannel c = SocketChannel.open(s.getLocalAddress())) { return sel.select(20_000); } } });
    ask("a selector is woken", () -> { try (Selector sel = Selector.open()) { new Thread(sel::wakeup).start(); return sel.select(); } });
    ask("datagrams", () -> { try (DatagramSocket a = new DatagramSocket(0, InetAddress.getLoopbackAddress()); DatagramSocket b = new DatagramSocket(0, InetAddress.getLoopbackAddress())) { a.send(new DatagramPacket(new byte[] { 3 }, 1, b.getLocalSocketAddress())); DatagramPacket p = new DatagramPacket(new byte[5], 5); b.receive(p); return p.getData()[0]; } });
    ask("an asynchronous file", () -> { Path f = dir.resolve("async"); Files.writeString(f, "abc"); try (AsynchronousFileChannel c = AsynchronousFileChannel.open(f)) { ByteBuffer b = ByteBuffer.allocate(9); return c.read(b, 0).get(); } });
    ask("cards of the network", () -> NetworkInterface.getNetworkInterfaces().hasMoreElements());
    ask("a name looked up", () -> InetAddress.getByName("localhost").isLoopbackAddress());
    ask("a pipe", () -> { Pipe p = Pipe.open(); new Thread(() -> { try { p.sink().write(ByteBuffer.wrap(new byte[] { 8 })); } catch (IOException e) { } }).start(); ByteBuffer b = ByteBuffer.allocate(1); p.source().read(b); return b.get(0); });
    ask("a program is run", () -> { Process p = new ProcessBuilder(java(), "-Xmx64m", "-cp", System.getProperty("java.class.path"), "Calls", "one").redirectErrorStream(true).start(); String s = p.inputReader().lines().reduce("", (a, b) -> b); return s + " " + p.waitFor(); });
    ask("a program by Runtime.exec", () -> { Process p = Runtime.getRuntime().exec(new String[] { java(), "-Xmx64m", "-cp", System.getProperty("java.class.path"), "Calls", "two" }); String s = p.inputReader().readLine(); return s + " " + p.waitFor(); });
    ask("a program is ended", () -> { Process p = new ProcessBuilder(java(), "-Xmx64m", "-version").start(); p.destroyForcibly(); p.waitFor(); return p.isAlive(); });
    // Each of these children has all its threads computing, its first one too where it says so.
    ask("a program that computes is asked to end", () -> { Process p = busyChild("spin"); var in = p.inputReader(); String s = in.readLine(); p.toHandle().destroy(); return s + " " + in.readLine() + " " + p.waitFor(); });
    ask("one is killed", () -> { Process p = busyChild("spin"); String s = p.inputReader().readLine(); p.destroyForcibly(); return s + " " + p.waitFor(); });
    ask("one is asked for its threads", () -> { Process p = busyChild("spin"); var in = p.inputReader(); in.readLine(); new ProcessBuilder("sh", "-c", "kill -3 " + p.pid()).start().waitFor(); String s; do s = in.readLine(); while (s != null && !s.startsWith("Full thread dump")); p.destroyForcibly(); p.waitFor(); return s == null ? "nothing" : s.substring(0, 16); });
    ask("one whose first thread is done", () -> { Process p = busyChild("leave"); return p.inputReader().readLine() + " " + p.waitFor(); });
    ask("one that halts", () -> { Process p = busyChild("halt"); return p.inputReader().readLine() + " " + p.waitFor(); });
    ask("one whose timer ends it", () -> { Process p = busyChild("timer"); return p.inputReader().readLine() + " " + p.waitFor(); });
    ask("a program that is not there", () -> { try { new ProcessBuilder("/no/such/program").start(); return "started"; } catch (IOException e) { return "refused"; } });
    ask("this program's own handle", () -> ProcessHandle.current().isAlive());
    ask("a signal raised", () -> { CountDownLatch l = new CountDownLatch(1); sun.misc.Signal.handle(new sun.misc.Signal("USR2"), s -> l.countDown()); sun.misc.Signal.raise(new sun.misc.Signal("USR2")); return l.await(30, TimeUnit.SECONDS); });
    ask("a signal from the C library", () -> { CountDownLatch l = new CountDownLatch(1); sun.misc.Signal.handle(new sun.misc.Signal("WINCH"), s -> l.countDown()); Linker k = Linker.nativeLinker(); int pid = (int) ProcessHandle.current().pid(); int r = (int) k.downcallHandle(k.defaultLookup().findOrThrow("kill"), FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)).invokeExact(pid, 28); return r + " " + l.await(30, TimeUnit.SECONDS); });
    ask("20 more signals, one by one", () -> { Semaphore had = new Semaphore(0); sun.misc.Signal.handle(new sun.misc.Signal("WINCH"), s -> had.release()); Linker k = Linker.nativeLinker(); MethodHandle kill = k.downcallHandle(k.defaultLookup().findOrThrow("kill"), FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)); int n = 0; for (int i = 0; i < 20; i++) { int r = (int) kill.invokeExact((int) ProcessHandle.current().pid(), 28); if (had.tryAcquire(30, TimeUnit.SECONDS)) n++; } return n; });
    ask("a call of the C library", () -> { Linker k = Linker.nativeLinker(); return (int) k.downcallHandle(k.defaultLookup().findOrThrow("abs"), FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)).invokeExact(-5); });
    ask("ten functions of C, each of another type", () -> { ValueLayout i = ValueLayout.JAVA_INT, d = ValueLayout.JAVA_DOUBLE, f = ValueLayout.JAVA_FLOAT, l = ValueLayout.JAVA_LONG;
        Object[][] c = { { "ldexp", d, d, i, 1.5, 3 }, { "pow", d, d, d, 2.0, 5.0 }, { "sqrt", d, d, 2.25 }, { "sqrtf", f, f, 2.25f }, { "hypotf", f, f, f, 3f, 4f }, { "fma", d, d, d, d, 2.0, 3.0, 4.0 }, { "llabs", l, l, -9L }, { "ilogb", i, d, 1024.0 }, { "llround", l, d, 2.5 }, { "ldexpf", f, f, i, 1.5f, 2 } };
        Linker k = Linker.nativeLinker(); StringBuilder all = new StringBuilder();
        for (Object[] one : c) { int n = one.length / 2 - 1; MemoryLayout[] in = new MemoryLayout[n]; Object[] given = new Object[n]; for (int j = 0; j < n; j++) { in[j] = (MemoryLayout) one[2 + j]; given[j] = one[2 + n + j]; }
            all.append(k.downcallHandle(k.defaultLookup().findOrThrow((String) one[0]), FunctionDescriptor.of((MemoryLayout) one[1], in)).invokeWithArguments(given)).append(' '); }
        return all; });
    ask("a function for C to call", () -> { Linker k = Linker.nativeLinker(); try (Arena a = Arena.ofConfined()) {
        FunctionDescriptor d = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT);
        MemorySegment f = k.upcallStub(MethodHandles.lookup().findStatic(Calls.class, "up", MethodType.methodType(int.class, int.class, int.class)), d, a);
        return (int) k.downcallHandle(f, d).invokeExact(3, 4); } });
    ask("30 of them, each freed", () -> { Linker k = Linker.nativeLinker(); FunctionDescriptor d = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT); int s = 0;
        for (int i = 0; i < 30; i++) try (Arena a = Arena.ofConfined()) { s += (int) k.downcallHandle(k.upcallStub(MethodHandles.lookup().findStatic(Calls.class, "up", MethodType.methodType(int.class, int.class, int.class)), d, a), d).invokeExact(1, i); } return s; });
    ask("qsort by Java's order", () -> { Linker k = Linker.nativeLinker(); try (Arena a = Arena.ofShared()) {
        ValueLayout p = ValueLayout.ADDRESS.withTargetLayout(ValueLayout.JAVA_INT); ValueLayout size = (ValueLayout) k.canonicalLayouts().get("size_t");
        MemorySegment f = k.upcallStub(MethodHandles.lookup().findStatic(Calls.class, "order", MethodType.methodType(int.class, MemorySegment.class, MemorySegment.class)), FunctionDescriptor.of(ValueLayout.JAVA_INT, p, p), a);
        MemorySegment m = a.allocateFrom(ValueLayout.JAVA_INT, 5, 1, 4, 2, 3);
        MethodHandle q = k.downcallHandle(k.defaultLookup().findOrThrow("qsort"), FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, size, size, ValueLayout.ADDRESS));
        if (size.byteSize() == 8) q.invokeExact(m, 5L, 4L, f); else q.invokeExact(m, 5, 4, f);
        return Arrays.toString(m.toArray(ValueLayout.JAVA_INT)); } });
    ask("traces of all threads", () -> Thread.getAllStackTraces().size() > 4);
    ask("a trace of one that computes", () -> { for (Thread t : Thread.getAllStackTraces().keySet()) if (t.getName().equals("Thread-1")) return t.getStackTrace().length > 0; return "none"; });
    ask("the beans of threads", () -> ManagementFactory.getThreadMXBean().dumpAllThreads(true, true).length > 4);
    ask("no deadlock found", () -> ManagementFactory.getThreadMXBean().findDeadlockedThreads() == null);
    ask("the beans of memory", () -> ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() > 0);
    ask("processors", () -> Runtime.getRuntime().availableProcessors() > 0);
    ask("300 classes defined", () -> { byte[] b; try (InputStream in = Calls.class.getResourceAsStream("Calls$Small.class")) { b = in.readAllBytes(); } int s = 0; for (int i = 0; i < 300; i++) { var m = new Loader(b).loadClass("Calls$Small").getDeclaredMethod("two"); m.setAccessible(true); s += (int) m.invoke(null); } return s; });
    ask("classes unloaded", () -> { System.gc(); System.gc(); return "done"; });
    ask("lambdas and strings", () -> { Function<Integer, String> f = x -> "n" + x + '.' + kept.getClass().getSimpleName().length(); return f.apply(4); });
    ask("a switch by pattern", () -> { Shape s = new Line(1, 2); return switch (s) { case Dot(int x) -> x; case Line(int a, int b) -> a + b; }; });
    ask("a proxy", () -> ((Supplier<?>) java.lang.reflect.Proxy.newProxyInstance(Calls.class.getClassLoader(), new Class<?>[] { Supplier.class }, (p, m, a) -> m.getName())).get());
    ask("a biased handle", () -> { VarHandle v = MethodHandles.arrayElementVarHandle(int[].class); int[] a = new int[2]; v.setVolatile(a, 1, 5); return v.compareAndSet(a, 1, 5, 6) + " " + a[1]; });
    ask("a switch point", () -> { SwitchPoint s = new SwitchPoint(); MethodHandle a = MethodHandles.constant(int.class, 1), b = MethodHandles.constant(int.class, 2), g = s.guardWithTest(a, b); int x = (int) g.invokeExact(); SwitchPoint.invalidateAll(new SwitchPoint[] { s }); return x * 10 + (int) g.invokeExact(); });
    ask("deflate and back", () -> { byte[] in = new byte[100_000]; Arrays.fill(in, (byte) 3); Deflater d = new Deflater(); d.setInput(in); d.finish(); byte[] out = new byte[5000]; int n = d.deflate(out); Inflater i = new Inflater(); i.setInput(out, 0, n); return i.inflate(new byte[200_000]); });
    ask("random numbers", () -> new java.security.SecureRandom().generateSeed(8).length);
    ask("a digest", () -> java.security.MessageDigest.getInstance("SHA-256").digest(new byte[3])[0]);
    ask("a key pair", () -> java.security.KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic().getAlgorithm());
    ask("a picture written and read", () -> { var i = new java.awt.image.BufferedImage(9, 5, 1); var o = new ByteArrayOutputStream(); javax.imageio.ImageIO.write(i, "jpg", o); return javax.imageio.ImageIO.read(new ByteArrayInputStream(o.toByteArray())).getWidth(); });
    ask("text drawn", () -> { var i = new java.awt.image.BufferedImage(90, 30, 1); var g = i.createGraphics(); g.drawString("Text", 5, 20); g.dispose(); int n = 0; for (int x = 0; x < 90; x++) for (int y = 0; y < 30; y++) if ((i.getRGB(x, y) & 0xffffff) != 0) n++; return n > 10; });
    ask("a shutdown hook and all locks", () -> { Runtime.getRuntime().addShutdownHook(new Thread(() -> { System.out.println("hook"); System.out.flush(); })); ReentrantLock l = new ReentrantLock(); l.lock(); l.unlock(); return "ready"; });
    ask("a call of HTTP", () -> { var s = com.sun.net.httpserver.HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0); s.createContext("/", x -> { x.sendResponseHeaders(200, 2); x.getResponseBody().write(new byte[] { 'o', 'k' }); x.close(); }); s.start(); try { return new String(URI.create("http://127.0.0.1:" + s.getAddress().getPort() + "/").toURL().openStream().readAllBytes()); } finally { s.stop(0); } });
    System.exit(3);
  }

  static void make(java.lang.ref.Cleaner c, CountDownLatch l) { c.register(new Object(), l::countDown); }
  static class ReferenceProbe {
    java.lang.ref.WeakReference<Object> r = new java.lang.ref.WeakReference<>(new Object());
    Object probe() throws Exception { while (r.get() != null) { System.gc(); Thread.sleep(1); } return "cleared"; }
  }
}
