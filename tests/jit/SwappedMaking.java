// release: 27
// timeout: 120
import java.io.*;
import java.lang.instrument.*;
import java.util.*;
import java.util.jar.*;
// A class is redefined while threads are making objects or taking locks in compiled code, which ends there and goes on in the interpreter, behind the very instruction: what was made is there, once,
// with what the expression stack held below it. Each kind has a Java of its own, because the first redefinition ends all compiled code; most of a thread's time goes into what is asked.
public class SwappedMaking {
  static class Other { int n; int get() { return n + 1; } }
  static class Large { long a, b, c, d, e, f, g, h; int n = 3; Large next; protected void finalize() { } }
  static Instrumentation instrumentation; static volatile boolean over; static volatile int going;
  public static void premain(String a, Instrumentation i) { instrumentation = i; }
  static final Object lock = new Object(); static int inside; static volatile int sink;
  static int object(int i, int n) { return i * 3 + new Large().n - i * 3 - 3; }
  static int array(int i, int n) { return i * 3 + new int[n].length - i * 3 - n; }
  static int objects(int i, int n) { return i * 3 + new String[n].length - i * 3 - n; }
  static int table(int i, int n) { return i * 3 + new int[3][n >> 2].length - i * 3 - 3 + new int[2][n >> 6][2].length - 2; }
  static int block(int i, int n) { int r = i * 3; synchronized (lock) { int was = inside++; r += spin(i); if (inside != was + 1) r += 1000; inside--; } return r - i * 3; }
  static synchronized int method(int i, int n) { int was = inside++; int r = i * 3 + spin(i); if (inside != was + 1) r += 1000; inside--; return r - i * 3; }
  static int spin(int i) { int r = i; for (int k = 0; k < 40; k++) r = r * 31 + k; sink = r; return 0; }
  static int ask(String kind, int i, int n) { return switch (kind) { case "object" -> object(i, n); case "array" -> array(i, n); case "objects" -> objects(i, n); case "table" -> table(i, n); case "block" -> block(i, n); default -> method(i, n); }; }
  static final String[] KINDS = { "object", "array", "objects", "table", "block", "method" };
  public static void main(String[] a) throws Exception {
    if (a.length == 0) {
      Manifest m = new Manifest(); java.util.jar.Attributes t = m.getMainAttributes();
      t.putValue("Manifest-Version", "1.0"); t.putValue("Premain-Class", "SwappedMaking"); t.putValue("Can-Redefine-Classes", "true");
      try (JarOutputStream j = new JarOutputStream(new FileOutputStream("agent.jar"), m)) { }
      for (String kind : KINDS) for (int round = 0; round < 2; round++) {
        Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-Xmx300m", "-javaagent:agent.jar", "-cp", System.getProperty("java.class.path"), "SwappedMaking", kind).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes()); int n = 0; for (String l : out.split("\n")) if (!l.startsWith("NOTE") && !l.startsWith("orivon: ") && !l.contains("warning") && !l.equals("#") && n++ < 6) System.out.println(l);
        System.out.println(kind + " ended with " + p.waitFor());
      }
      return;
    }
    String kind = a[0]; int[] wrong = new int[4]; List<Thread> all = new ArrayList<>();
    for (int t = 0; t < wrong.length; t++) { int id = t; Thread x = new Thread(() -> { try { for (int i = 0; !over; i++) { if (ask(kind, i, 6000 + (i & 1023)) != 0) wrong[id]++; if (i == 3000) synchronized (wrong) { going++; } } } catch (Throwable e) { e.printStackTrace(); wrong[id] = -1; } }); x.start(); all.add(x); }
    while (going < wrong.length) Thread.sleep(5); Thread.sleep(100);
    byte[] b; try (InputStream in = SwappedMaking.class.getResourceAsStream("SwappedMaking$Other.class")) { b = in.readAllBytes(); }
    new Other().get(); instrumentation.redefineClasses(new ClassDefinition(Other.class, b)); Thread.sleep(100); over = true; for (Thread x : all) x.join();
    System.out.println(Arrays.toString(wrong) + " " + inside);
  }
}
