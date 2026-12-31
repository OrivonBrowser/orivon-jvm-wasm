// release: 17
// timeout: 120
// vm: -XX:+IgnoreUnrecognizedVMOptions
// An access by a VarHandle is copied into the method that asks for it: nothing a program prints shows that, so this one asks the compiler. It runs itself twice with
// -XX:+PrintWasmJIT, as ever and with -XX:-WasmJITInline, and holds that each method below is much longer in the first run. A Java that says nothing of its compiled
// methods, as desktop Java, has nothing to hold and prints the same lines.
import java.lang.invoke.*;
import java.nio.*;
import java.util.*;
import java.util.regex.*;

public class AccessCopied {
  int f; long g; static int shared; static final int N = 6000;
  static final VarHandle F, G, S, A = MethodHandles.arrayElementVarHandle(int[].class), B = MethodHandles.byteArrayViewVarHandle(int[].class, ByteOrder.BIG_ENDIAN),
    L = MethodHandles.byteBufferViewVarHandle(int[].class, ByteOrder.LITTLE_ENDIAN);
  static {
    try {
      F = MethodHandles.lookup().findVarHandle(AccessCopied.class, "f", int.class); G = MethodHandles.lookup().findVarHandle(AccessCopied.class, "g", long.class); S = MethodHandles.lookup().findStaticVarHandle(AccessCopied.class, "shared", int.class);
    } catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
  }
  static int field(AccessCopied o, int i) { F.setVolatile(o, i); return (int) F.get(o) + (int) F.getAndAdd(o, 1); }
  static int statics(int i) { S.set(i); return (int) S.getVolatile() + (int) S.getAndSet(i); }
  static int array(int[] a, int i) { A.set(a, i & 15, i); return (int) A.get(a, i & 15) + (A.compareAndSet(a, i & 15, i, 1) ? 1 : 0); }
  static int bytes(byte[] a, int i) { B.set(a, 4 * (i & 15), i); return (int) B.get(a, 4 * (i & 15)); }
  static int buffer(ByteBuffer a, int i) { L.set(a, 4 * (i & 15), i); return (int) L.get(a, 4 * (i & 15)); }
  // A result that nobody takes goes the guard's other way.
  static int dropped(AccessCopied o, int i) { F.getAndAdd(o, i); F.getAndAdd(o, 1); return o.f; }
  static int droppedLong(AccessCopied o, int i) { G.getAndAdd(o, (long) i); G.getAndAdd(o, 1L); return (int) o.g; }

  static void work() {
    AccessCopied o = new AccessCopied(); int[] a = new int[16]; byte[] b = new byte[64]; ByteBuffer c = ByteBuffer.allocate(64); long sum = 0;
    for (int r = 0; r < 3; r++) for (int i = 0; i < N; i++) sum = sum * 31 + field(o, i) + statics(i) + array(a, i) + bytes(b, i) + buffer(c, i) + dropped(o, i) + droppedLong(o, i);
    System.out.println("sum " + sum);
  }

  /** The longest code made of each method of this class, and under "" the sum the run printed. */
  static Map<String, String> child(String option) throws Exception {
    Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-XX:+IgnoreUnrecognizedVMOptions", "-XX:+PrintWasmJIT", option, "-cp",
      System.getProperty("java.class.path"), "AccessCopied", "work").redirectError(ProcessBuilder.Redirect.INHERIT).start();
    var made = new TreeMap<String, String>();
    Pattern line = Pattern.compile("wasm jit: \\S+ AccessCopied\\.(\\w+)\\(.*, (\\d+) bytes,");
    try (var in = p.inputReader()) {
      for (String s; (s = in.readLine()) != null; ) {
        if (s.startsWith("sum ")) made.put("", s);
        Matcher m = line.matcher(s);
        if (m.find()) made.merge(m.group(1), m.group(2), (x, y) -> Integer.parseInt(x) > Integer.parseInt(y) ? x : y);
      }
    }
    if (p.waitFor() != 0) made.put("", "ended " + p.exitValue());
    return made;
  }

  public static void main(String[] args) throws Exception {
    if (args.length > 0) { work(); return; }
    var copied = child("-XX:+WasmJITInline"); var called = child("-XX:-WasmJITInline");
    System.out.println(copied.get("") + " " + called.get(""));
    for (String name : new String[] { "field", "statics", "array", "bytes", "buffer", "dropped", "droppedLong" }) {
      String x = copied.get(name), y = called.get(name);
      boolean held = copied.size() == 1 && called.size() == 1 || x != null && y != null && Integer.parseInt(x) > Integer.parseInt(y) * 3 / 2;
      System.out.println("copied " + name + " " + (held ? "true" : "false " + x + " against " + y));
    }
  }
}
