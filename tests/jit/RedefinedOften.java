// release: 27
// timeout: 180
// Methods that are replaced 150 times, their old versions freed, while threads run compiled loops that call them. What makes a loop come to a safepoint differs: an
// allocation of each kind, a lock, a call, nothing at all. No thread may see a version older than one it has seen, or anything else than a version.
import java.io.*;
import java.lang.classfile.*;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.instrument.*;
import java.util.*;
import java.util.jar.*;

public class RedefinedOften {
  public static class Hot {
    static int own(int x) { int s = 0; for (int i = 0; i < 2; i++) s += x; return s - x - x + 1000; }
    static int small() { return 1000; }
    int virtual() { return 1000; }
    final int fixed(int a, int b) { try { return a - b + 1000; } finally { count++; } }
    int count;
  }
  static volatile boolean stop; static volatile Object sink; static volatile int wrong;
  static int checked(int seen, int last) { if (seen < last || seen < 1000 || seen > 1200) { wrong++; System.out.println("saw " + seen + " after " + last); } return seen; }
  static void objects() { Hot h = new Hot(); int a = 0, b = 0; while (!stop) { sink = new Object[] { new Hot() }; if (Hot.own(3) != a) a = checked(Hot.own(3), a); sink = new Hot(); if (h.fixed(2, 2) != b) b = checked(h.fixed(2, 2), b); } }
  static void arrays() { Hot h = new Hot(); int a = 0, b = 0, n = 0; while (!stop) { int[] x = new int[n = n + 17 & 4095]; x = x.length > 5 ? x : new int[6]; if (Hot.own(x[5]) != a) a = checked(Hot.own(x[5]), a); sink = new long[3][n & 31]; if (Hot.small() != b) b = checked(Hot.small(), b); sink = new Hot[n]; } }
  static void locks(Object lock) { Hot h = new Hot(); int a = 0, b = 0; while (!stop) { synchronized (lock) { if (Hot.own(1) != a) a = checked(Hot.own(1), a); } if (h.virtual() != b) b = checked(h.virtual(), b); } }
  static void none() { Hot h = new Hot(); int a = 0, b = 0; while (!stop) { int s = Hot.small(); if (s != a) a = checked(s, a); int v = Hot.own(9); if (v != b) b = checked(v, b); } }
  static volatile int now = 1000;  // the version that is there for sure
  static void old(int v, int n) { wrong++; System.out.println("still " + v + " where " + n + " is there"); }
  /** Comes to a safepoint in allocations alone, and goes on in the middle of its code: that has to see the new version at once. */
  static void between() { int n, v; while (!stop) {
    sink = new int[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new long[2][3]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot(); n = now; if ((v = Hot.small()) < n) old(v, n);
    sink = new int[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new long[2][3]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot(); n = now; if ((v = Hot.small()) < n) old(v, n);
    sink = new int[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new long[2][3]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot(); n = now; if ((v = Hot.small()) < n) old(v, n);
    sink = new int[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new long[2][3]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot(); n = now; if ((v = Hot.small()) < n) old(v, n);
    sink = new int[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new long[2][3]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot(); n = now; if ((v = Hot.small()) < n) old(v, n);
    sink = new int[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new long[2][3]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot(); n = now; if ((v = Hot.small()) < n) old(v, n);
    sink = new int[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new long[2][3]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot(); n = now; if ((v = Hot.small()) < n) old(v, n);
    sink = new int[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot[250000]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new long[2][3]; n = now; if ((v = Hot.small()) < n) old(v, n); sink = new Hot(); n = now; if ((v = Hot.small()) < n) old(v, n); } }
  static Instrumentation instrumentation;
  public static void premain(String a, Instrumentation i) { instrumentation = i; }
  public static void main(String[] args) throws Exception {
    if (args.length == 0) {
      Manifest m = new Manifest(); java.util.jar.Attributes a = m.getMainAttributes();
      a.putValue("Manifest-Version", "1.0"); a.putValue("Premain-Class", "RedefinedOften"); a.putValue("Can-Redefine-Classes", "true");
      try (JarOutputStream j = new JarOutputStream(new FileOutputStream("agent.jar"), m)) { }
      for (int round = 0; round < 3; round++) {
        Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-Xmx48m", "-javaagent:agent.jar", "-cp", System.getProperty("java.class.path"), "RedefinedOften", "run").redirectError(ProcessBuilder.Redirect.INHERIT).start();
        for (String l : new String(p.getInputStream().readAllBytes()).split("\n")) if (!l.startsWith("NOTE")) System.out.println(l);
        System.out.println("ended with " + p.waitFor());
      }
      return;
    }
    Object lock = new Object(); List<Thread> all = new ArrayList<>();
    for (Runnable r : new Runnable[] { RedefinedOften::objects, RedefinedOften::arrays, () -> locks(lock), () -> locks(lock), RedefinedOften::none, RedefinedOften::between, RedefinedOften::between }) { Thread t = new Thread(r); t.start(); all.add(t); }
    Thread.sleep(1500);
    byte[] b; try (InputStream in = Hot.class.getResourceAsStream("RedefinedOften$Hot.class")) { b = in.readAllBytes(); }
    ClassFile f = ClassFile.of(); ClassModel model = f.parse(b);
    for (int k = 1; k <= 150; k++) {
      int version = 1000 + k;
      instrumentation.redefineClasses(new ClassDefinition(Hot.class, f.transformClass(model, ClassTransform.transformingMethodBodies(
        (x, e) -> { if (e instanceof ConstantInstruction c && c.constantValue().equals(1000)) x.sipush(version); else x.with(e); }))));
      now = version; if (k % 5 == 0) System.gc(); else if (k % 3 == 0) Thread.sleep(20);
    }
    Thread.sleep(500); stop = true; for (Thread t : all) t.join();
    System.out.println("wrong " + wrong + ", now " + Hot.own(4) + " " + Hot.small() + " " + new Hot().virtual() + " " + new Hot().fixed(1, 1));
  }
}
