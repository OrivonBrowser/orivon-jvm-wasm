// release: 27
// timeout: 120
import java.io.*;
import java.lang.classfile.*;
import java.lang.instrument.*;
import java.util.jar.*;
// A loop that is running when the methods it calls are replaced (an agent, a debugger's "apply changes").
public class SwappedUnder {
  public static class Hot {
    static int small(int x) { return x + 1; }
    static int large(int x) { int r = x; for (int i = 0; i < 3; i++) { r = r * 31 + i; r ^= r >>> 3; r += x * 7; r = r * 17 + (x ^ i); r ^= r << 2; r += 11 * i; r ^= x; r = r * 13 + 5; r ^= r >>> 7; } return r == 0x12345 ? 0 : 1; }
  }
  static Instrumentation instrumentation; static volatile long end; static volatile boolean call = true;
  public static void premain(String a, Instrumentation i) { instrumentation = i; }
  static byte[] other() throws IOException {
    byte[] b; try (InputStream in = SwappedUnder.class.getResourceAsStream("SwappedUnder$Hot.class")) { b = in.readAllBytes(); }
    ClassFile f = ClassFile.of();
    return f.transformClass(f.parse(b), ClassTransform.transformingMethodBodies(m -> m.methodName().equalsString("small") || m.methodName().equalsString("large"), new CodeTransform() {
      public void accept(CodeBuilder x, CodeElement e) { } public void atEnd(CodeBuilder x) { x.bipush(100).ireturn(); } }));
  }
  static String until(boolean small) {
    int seen = 0;
    while (true) {
      int v = small ? Hot.small(0) : call ? Hot.large(0) : 1;
      if ((++seen & 1023) == 0 && System.nanoTime() - end > 0) return "runs the old one 5 s later";
      if (v == 100) return "sees the new method";
    }
  }
  public static void main(String[] a) throws Exception {
    if (a.length == 0) {
      Manifest m = new Manifest(); java.util.jar.Attributes t = m.getMainAttributes();
      t.putValue("Manifest-Version", "1.0"); t.putValue("Premain-Class", "SwappedUnder"); t.putValue("Can-Redefine-Classes", "true");
      try (JarOutputStream j = new JarOutputStream(new FileOutputStream("agent.jar"), m)) { }
      for (String mode : new String[] { "small", "later" }) {
        Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-javaagent:agent.jar", "-cp", System.getProperty("java.class.path"), "SwappedUnder", mode).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes()); int n = 0; for (String l : out.split("\n")) if (!l.startsWith("NOTE") && !l.startsWith("orivon: ") && !l.equals("#") && n++ < 6) System.out.println(l);
        System.out.println(mode + " ended with " + p.waitFor());
      }
      return;
    }
    for (int i = 0; i < 1000; i++) { Hot.small(i); Hot.large(i); }
    end = System.nanoTime() + 1_000_000_000L; until(a[0].equals("small")); end = System.nanoTime() + 100_000_000_000L;
    Thread t = new Thread(() -> { try { Thread.sleep(1000); call = false; Thread.sleep(500); instrumentation.redefineClasses(new ClassDefinition(Hot.class, other())); end = System.nanoTime() + 5_000_000_000L;
      for (int i = 0; i < 4; i++) { System.gc(); Thread.sleep(100); instrumentation.redefineClasses(new ClassDefinition(Hot.class, other())); } call = true; } catch (Throwable e) { e.printStackTrace(); } });
    t.start();
    System.out.println("a loop on " + a[0] + ": " + until(a[0].equals("small")));
    t.join(); System.out.println("called anew: " + Hot.small(0) + " " + Hot.large(0));
  }
}
