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
      Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-javaagent:agent.jar", "-cp", System.getProperty("java.class.path"), "Redefined", "x").redirectError(ProcessBuilder.Redirect.INHERIT).start();
      for (String l : new String(p.getInputStream().readAllBytes()).split("\n")) if (!l.startsWith("NOTE")) System.out.println(l);
      System.out.println("ended with " + p.waitFor());
      return;
    }
    System.out.println(Hot.calls(20000));
    System.out.println(Hot.across(20000));
    System.out.println(Hot.calls(20000) + " " + Hot.step(1));
  }
}
