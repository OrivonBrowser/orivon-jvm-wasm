// vm: -Xmn2m
import java.lang.invoke.*;

/** A recursion through method handles that uses the stack up, again and again with a small young generation: the error is made, and a collection comes, at the call through the handle. */
public class HandleOverflow {
  static final MethodHandle STATIC, VIRTUAL, FACE;
  interface Down { int down(Object a, int n) throws Throwable; }
  static {
    try {
      MethodHandles.Lookup l = MethodHandles.lookup();
      STATIC = l.findStatic(HandleOverflow.class, "down", MethodType.methodType(int.class, Object.class, int.class));
      VIRTUAL = l.findVirtual(HandleOverflow.class, "virt", MethodType.methodType(int.class, Object.class, int.class));
      FACE = l.findVirtual(Down.class, "down", MethodType.methodType(int.class, Object.class, int.class));
    } catch (ReflectiveOperationException e) { throw new Error(e); }
  }
  static int down(Object a, int n) throws Throwable { return (int) STATIC.invokeExact(a, n + 1) + 1; }
  int virt(Object a, int n) throws Throwable { return (int) VIRTUAL.invokeExact(this, a, n + 1) + 1; }
  static final Down face = new Down() { public int down(Object a, int n) throws Throwable { return (int) FACE.invokeExact((Down) this, a, n + 1) + 1; } };
  interface Run { int run() throws Throwable; }
  static void many(String what, Run r) {
    int over = 0; Object keep = null;
    for (int i = 0; i < 150; i++) {
      try { r.run(); } catch (StackOverflowError e) { over++; keep = e; } catch (Throwable e) { System.out.println(e); }
    }
    System.out.println(what + ": " + over + " StackOverflowErrors, " + (keep != null));
  }
  public static void main(String[] a) {
    many("a static method", () -> down("x", 0));
    many("a virtual method", () -> new HandleOverflow().virt("y", 0));
    many("an interface's method", () -> face.down(new int[1], 0));
  }
}
