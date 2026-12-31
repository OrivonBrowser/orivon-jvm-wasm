// release: 27
// timeout: 120
import java.io.*;
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.instrument.*;
import java.lang.invoke.*;
import java.util.jar.*;
import static java.lang.constant.ConstantDescs.*;

// A class is redefined while compiled code waits for the VM: for a lock that another thread holds, and for a collection that finds no room for an array. The code may not go on, and
// the interpreter goes on for it: behind the instruction when it did its work, at the instruction when it threw. Each Java redefines once, so each case has its own, several times.
public class RedefinedInside {
  static class Other { int n; int get() { return n + 1; } }
  static Instrumentation instrumentation;
  public static void premain(String a, Instrumentation i) { instrumentation = i; }
  static void redefine() throws Exception {
    byte[] b; try (InputStream in = RedefinedInside.class.getResourceAsStream("RedefinedInside$Other.class")) { b = in.readAllBytes(); }
    new Other().get(); instrumentation.redefineClasses(new ClassDefinition(Other.class, b));
  }

  static final Object gate = new Object(), own = new Object();
  static long sum;
  static void locks() { for (int i = 0; i < 20_000; i++) { Object o = i == 5000 ? gate : own; synchronized (o) { sum += i; } } }
  static void lock() throws Exception {
    Thread t = new Thread(RedefinedInside::locks);
    synchronized (gate) { t.start(); while (t.getState() != Thread.State.BLOCKED) Thread.sleep(2); redefine(); }
    t.join();
    synchronized (own) { synchronized (gate) { System.out.println("sum " + sum); } }
  }

  /** `for (;;) try { new long[n]; } catch (OutOfMemoryError e) {}` with a handler that covers the allocating instruction and not one byte more. */
  public static volatile int turns;
  public static volatile boolean stop, full;
  static MethodHandle filler() throws Exception {
    ClassDesc me = ClassDesc.of("RedefinedInside");
    var made = MethodHandles.lookup().defineClass(ClassFile.of().build(ClassDesc.of("Fills"), c -> c.withMethodBody("fill", MethodTypeDesc.of(CD_int, CD_int), ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> {
      Label top = x.newLabel(), start = x.newLabel(), end = x.newLabel(), handler = x.newLabel(), next = x.newLabel(), out = x.newLabel();
      x.iconst_0().istore(1).labelBinding(top).getstatic(me, "stop", CD_boolean).ifne(out).iload(0).labelBinding(start).newarray(TypeKind.LONG).labelBinding(end).pop().goto_(next)
       .labelBinding(handler).pop().iconst_1().putstatic(me, "full", CD_boolean).labelBinding(next).getstatic(me, "turns", CD_int).iconst_1().iadd().putstatic(me, "turns", CD_int).goto_(top).labelBinding(out).iconst_1().ireturn()
       .exceptionCatch(start, end, handler, ClassDesc.of("java.lang.OutOfMemoryError"));
    })));
    return MethodHandles.lookup().findStatic(made, "fill", MethodType.methodType(int.class, int.class));
  }
  static void alloc() throws Exception {
    // Enough live objects that a collection takes far longer than the rest of a turn.
    MethodHandle fill = filler(); String[] said = new String[1]; Object[] live = new Object[150_000]; byte[] big = new byte[20 << 20]; for (int i = 0; i < live.length; i++) live[i] = new int[20];
    // The loop runs on the main thread: a new one takes compiled code only after 20,000 rounds of the interpreter.
    Thread t = new Thread(() -> { try { while (turns < 150) Thread.sleep(1); redefine(); int then = turns; while (turns < then + 10) Thread.sleep(1); } catch (Exception e) { e.printStackTrace(); } stop = true; });
    t.setDaemon(true); t.start();
    try { said[0] = "filled " + (int) fill.invokeExact(5_000_000); } catch (Throwable e) { said[0] = "escaped " + e.getClass().getSimpleName(); }
    t.join();
    System.out.println(said[0] + " full " + full + " beside " + (live.length + big.length));
  }

  public static void main(String[] a) throws Throwable {
    if (a.length == 0) {
      Manifest m = new Manifest(); java.util.jar.Attributes t = m.getMainAttributes();
      t.putValue("Manifest-Version", "1.0"); t.putValue("Premain-Class", "RedefinedInside"); t.putValue("Can-Redefine-Classes", "true");
      try (JarOutputStream j = new JarOutputStream(new FileOutputStream("agent.jar"), m)) { }
      for (String kind : new String[] { "lock", "alloc", "alloc", "alloc", "alloc" }) {
        Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-Xmx64m", "-XX:+IgnoreUnrecognizedVMOptions", "-XX:WasmJITLoopThreshold=60", "-javaagent:agent.jar", "-cp", System.getProperty("java.class.path"), "RedefinedInside", kind).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes()); int n = 0; for (String l : out.split("\n")) if (!l.startsWith("NOTE") && !l.startsWith("orivon: ") && !l.contains("warning") && n++ < 6) System.out.println(l);
        System.out.println(kind + " ended with " + p.waitFor());
      }
    } else if (a[0].equals("lock")) lock(); else alloc();
  }
}
