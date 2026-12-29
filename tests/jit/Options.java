// release: 27
// timeout: 240
// The same work in a Java of its own for each set of options that the compiler, or what it asks, goes another way for: the answers must be those without any. Another Java takes
// no notice of the options it does not know.
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;

public class Options {
  static final String[] SETS = { "", "-XX:-UseWasmJIT", "-XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1", "-XX:-WasmJITInline -XX:WasmJITCallThreshold=20", "-XX:WasmJITRecompileExits=1 -XX:WasmJITCallThreshold=5", "-XX:+PrintWasmJIT -XX:WasmJITCallThreshold=5", "-XX:-UseTLAB", "-XX:+ZeroTLAB",
    "-XX:TLABSize=2k -XX:MinTLABSize=1k -XX:-ResizeTLAB -Xmn1m", "-XX:+WasmWeakMemory", "-XX:+WasmWeakMemory -XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1", "-XX:-UseFastAccessorMethods", "-XX:+UnlockDiagnosticVMOptions -XX:-UseObjectMonitorTable", "-XX:+UnlockDiagnosticVMOptions -XX:+UseObjectMonitorTable", "-XX:+UseParallelGC", "-XX:+UseG1GC", "-Xint", "-Xss256k", "-XX:-RewriteBytecodes" };
  interface Shape { long area(int k); default long twice(int k) { return area(k) * 2; } }
  record Square(int n) implements Shape { public long area(int k) { return (long) n * n + k; } }
  record Line(long n) implements Shape { public long area(int k) { return n ^ k; } public long twice(int k) { return k; } }
  static final class Final implements Shape { volatile int v; final int f; Final(int f) { this.f = f; } public long area(int k) { v = k; return v + f; } }
  /** Of many sizes: what a new object holds is 0. */
  static class Large { long a, b, c, d, e, f, g, h, i, j, k, l, m, n, o, p, q, r; Object z; int y; long sum() { return a + b + c + d + e + f + g + h + i + j + k + l + m + n + o + p + q + r + y + (z == null ? 1 : 0); } void set(int x) { a = x; r = -1; q = 5; y = 9; z = this; } }
  static class Small { byte b; Small next; }
  static synchronized int locked(int i) { return i * 3; }
  static long work(int rounds) throws Exception {
    long r = 1; Shape[] shapes = { new Square(3), new Line(1L << 40), new Final(8) }; Map<Object, Integer> map = new HashMap<>(); AtomicLong atomic = new AtomicLong(); Object[] kept = new Object[50];
    for (int i = 0; i < rounds; i++) {
      Shape s = shapes[i < rounds / 2 ? 0 : i % 3]; r = r * 31 + s.area(i) + s.twice(i) + locked(i); Large l = new Large(); r += l.sum(); l.set(i); r += l.sum(); kept[i % 50] = i % 3 == 0 ? l : new int[i % 200];
      byte[] b = new byte[i % 70]; for (byte x : b) r += x + 1; long[] m = new long[i % 9 + 1]; m[i % m.length] = i; r += m[0]; int[][] two = new int[i % 4 + 1][i % 3]; r += two.length + two[0].length; String[] t = new String[3]; t[1] = "t" + i % 100; r += (t[0] == null ? 1 : 0) + t[1].hashCode();
      map.merge(t[1], i, Integer::sum); atomic.addAndGet(i); if (i % 5 == 0) atomic.compareAndSet(atomic.get(), i); Small q = new Small(); q.next = new Small(); q.b = (byte) i; r += q.b + (q.next.next == null ? 1 : 0); System.arraycopy(m, 0, m, m.length / 2, m.length - m.length / 2); r += m[m.length - 1];
      try { r += new int[i % 11 == 0 ? -1 : 2].length; r += b[i % 80]; } catch (NegativeArraySizeException | ArrayIndexOutOfBoundsException e) { r += e.getMessage().length(); } synchronized (kept) { r ^= i; }
    }
    for (Object o : kept) r = r * 31 + (o instanceof Large l ? l.sum() : ((int[]) o).length); return r * 31 + new TreeMap<>(map).toString().hashCode() + atomic.get() + deep(500);
  }
  static int deep(int n) { return n == 0 ? 0 : 1 + deep(n - 1); }
  static void child() throws Exception {
    long all = work(6000); long[] each = new long[3]; Thread[] t = new Thread[3]; for (int i = 0; i < 3; i++) { int n = i; t[i] = new Thread(() -> { try { each[n] = work(2500); } catch (Exception e) { e.printStackTrace(); } }); t[i].start(); } for (Thread x : t) x.join();
    // What one thread writes in order, another sees in order.
    int[] a = new int[1]; AtomicInteger at = new AtomicInteger(); Final[] seen = new Final[1]; Thread reader = new Thread(() -> { int wrong = 0; for (int last = 0; last < 20000; ) { int now = at.get(); if (a[0] < now) wrong++; Final f = seen[0]; if (f != null && f.f == 0) wrong++; last = now; } System.out.println("wrong " + wrong); }); reader.start(); for (int i = 1; i <= 20000; i++) { a[0] = i; at.set(i); seen[0] = new Final(i); } reader.join();
    System.out.println("done " + Long.toHexString(all) + " " + each[0] + " " + (each[0] == each[1] && each[1] == each[2]));
  }
  public static void main(String[] args) throws Exception {
    if (args.length > 0) { child(); return; }
    for (String set : SETS) {
      List<String> c = new ArrayList<>(List.of(System.getProperty("java.home") + "/bin/java", "-XX:+IgnoreUnrecognizedVMOptions", "-XX:-OmitStackTraceInFastThrow", "-Xmx300m")); for (String o : set.split(" ")) if (!o.isEmpty()) c.add(o); c.addAll(List.of("-cp", System.getProperty("java.class.path"), "Options", "child"));
      Process p = new ProcessBuilder(c).redirectErrorStream(true).start(); StringBuilder said = new StringBuilder(); int compiled = 0;
      for (String l : new String(p.getInputStream().readAllBytes()).split("\n")) if (l.contains("wasm jit: ")) { compiled++; if (l.contains("not valid")) said.append(l).append('\n'); } else if (!l.contains("warning") && !l.startsWith("NOTE")) said.append(l).append("; ");
      int status = p.waitFor(); System.out.println("[" + set + "] " + said + status + (set.contains("Print") && System.getProperty("java.vm.name").contains("Zero") && compiled < 100 ? " and tells of " + compiled + " only" : ""));
    }
  }
}
