// release: 27
// timeout: 120
// Recursion that the virtual machine takes part in: each class's initializer asks for the next class, which a loader makes at that moment. So a call of Java from inside the machine finds no room at some
// depth. It has to throw a StackOverflowError as any other does, and leave everything whole: other threads do it again, on stacks of other sizes, and then ordinary work goes on.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.util.concurrent.atomic.AtomicInteger;
import static java.lang.constant.ConstantDescs.*;

public class InitDeep {
  static final AtomicInteger depth = new AtomicInteger(); static volatile int sink;
  public static int down() { return depth.incrementAndGet(); }
  static final class Chain extends ClassLoader {
    final boolean loads; Chain(boolean loads) { super(InitDeep.class.getClassLoader()); this.loads = loads; }
    protected Class<?> findClass(String name) throws ClassNotFoundException {
      if (!name.startsWith("C")) throw new ClassNotFoundException(name);
      int n = Integer.parseInt(name.substring(1)); ClassDesc me = ClassDesc.of(name), next = ClassDesc.of("C" + (n + 1));
      // Either the initializer needs the next class, or the class has it above it.
      byte[] b = ClassFile.of().build(me, c -> { c.withField("v", CD_int, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC); if (loads) c.withSuperclass(next);
        c.withMethodBody("<clinit>", MTD_void, ClassFile.ACC_STATIC, x -> { x.invokestatic(ClassDesc.of("InitDeep"), "down", MethodTypeDesc.of(CD_int)); if (loads) x.putstatic(me, "v", CD_int); else x.getstatic(next, "v", CD_int).iadd().putstatic(me, "v", CD_int); x.return_(); }); });
      return defineClass(name, b, 0, b.length);
    }
  }
  static int work(int n) { int r = n; for (int i = 0; i < 1000; i++) r = r * 31 + i; return n == 0 ? r : r ^ work(n - 1); }
  static String once(boolean loads) { try { Class.forName("C0", true, new Chain(loads)); return "ended"; } catch (StackOverflowError e) { return "StackOverflowError"; } catch (Throwable e) { return e.getClass().getSimpleName(); } }
  public static void main(String[] args) throws Exception {
    for (int kb : new int[] { 512, 1024, 2048 }) for (boolean loads : new boolean[] { false, true }) {
      String[] said = new String[3]; int before = depth.get();
      Thread t = new Thread(null, () -> { for (int i = 0; i < 3; i++) said[i] = once(loads); }, "deep", kb * 1024L); t.start(); t.join();
      System.out.println((loads ? "loads" : "begins") + " " + String.join(" ", said) + (loads || depth.get() - before > 50 ? " deep" : " only " + (depth.get() - before)) + " " + work(300));
    }
  }
}
