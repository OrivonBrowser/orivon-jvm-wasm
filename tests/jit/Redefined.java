// release: 27
// timeout: 120
// A class whose methods are hot, and compiled, gets others: from then on everybody has to run those, a method that is running until it returns excepted.
import java.io.*;
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.instrument.*;
import java.util.jar.*;
import static java.lang.constant.ConstantDescs.*;

public class Redefined {
  static final MethodTypeDesc INT = MethodTypeDesc.of(CD_int, CD_int), NONE = MethodTypeDesc.of(CD_int);
  public static class Hot {
    static int step(int x) { return x + 1; }
    int virtual(int x) { return x + 1; }
    static int calls(int n) { int t = 0; Hot h = new Hot(); for (int i = 0; i < n; i++) t += step(i) + h.virtual(i); return t; }
    /** Goes on in the old code: what it calls after the change is new. */
    static int across(int n) throws Exception { int before = step(1); for (int i = 0; i < n; i++) before += step(0) - 1; change(); return before * 1000 + step(1); }
  }
  /** A class that stays as it is, and whose code, compiled and running at that moment, has step and virtual in it. */
  static class Runs {
    static void maybe(boolean now) throws Exception { if (now) change(); }
    static int over(Hot h, int n, boolean now) throws Exception { int r = Hot.step(n) + h.virtual(n); maybe(now); r = r * 1000 + Hot.step(n); return r * 1000 + h.virtual(n); }
    static int deeper(Hot h, int n, boolean now) throws Exception { int r = over(h, n, now); return r + Hot.step(n); }
    static volatile boolean stop; static volatile int seen, rounds;
    static void loop() { Hot h = new Hot(); while (!stop) { seen = Hot.step(1) * 1000 + h.virtual(1); rounds++; } }
  }
  static Instrumentation instrumentation;
  public static void premain(String a, Instrumentation i) { instrumentation = i; }

  static byte[] original() throws IOException { try (InputStream in = Redefined.class.getResourceAsStream("Redefined$Hot.class")) { return in.readAllBytes(); } }
  /** The same class with 100 for each constant 1 of step and virtual. */
  static void change() throws Exception {
    ClassFile f = ClassFile.of();
    byte[] b = f.transformClass(f.parse(original()), ClassTransform.transformingMethodBodies(m -> m.methodName().equalsString("step") || m.methodName().equalsString("virtual"),
      (x, e) -> { if (e instanceof java.lang.classfile.instruction.ConstantInstruction c && c.constantValue().equals(1)) x.bipush(100); else x.with(e); }));
    instrumentation.redefineClasses(new ClassDefinition(Hot.class, b));
  }
  public static void main(String[] args) throws Exception {
    if (args.length == 0) {
      Manifest m = new Manifest(); java.util.jar.Attributes a = m.getMainAttributes();
      a.putValue("Manifest-Version", "1.0"); a.putValue("Premain-Class", "Redefined"); a.putValue("Can-Redefine-Classes", "true");
      try (JarOutputStream j = new JarOutputStream(new FileOutputStream("agent.jar"), m)) { }
      for (String how : new String[] { "across", "over" }) {
      Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-javaagent:agent.jar", "-cp", System.getProperty("java.class.path"), "Redefined", how).redirectError(ProcessBuilder.Redirect.INHERIT).start();
      for (String l : new String(p.getInputStream().readAllBytes()).split("\n")) if (!l.startsWith("NOTE")) System.out.println(l);
      System.out.println("ended with " + p.waitFor());
      }
      return;
    }
    System.out.println(Hot.calls(20000));
    Hot h = new Hot(); int t = 0; for (int i = 0; i < 3000; i++) t += Runs.deeper(h, i & 7, false); System.out.println(t);
    Thread loop = new Thread(Runs::loop); loop.start(); while (Runs.rounds < 1000000) Thread.sleep(50); Thread.sleep(300); System.out.println("loop " + Runs.seen);
    if (args[0].equals("over")) {
      System.out.println("over " + Runs.deeper(h, 1, true));
    } else System.out.println(Hot.across(20000));
    int before = Runs.rounds; while (Runs.rounds - before < 1000 && Runs.rounds >= before) Thread.sleep(10);
    System.out.println("loop " + Runs.seen); Runs.stop = true; loop.join();
    System.out.println(Hot.calls(20000) + " " + Hot.step(1));
  }
}
