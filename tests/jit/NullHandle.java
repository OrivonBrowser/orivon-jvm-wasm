import java.lang.invoke.*;

/** A call through a MethodHandle or a VarHandle that is null: who throws, and with which words. */
public class NullHandle {
  static MethodHandle mh; static VarHandle vh; int x;
  static void exact() throws Throwable { mh.invokeExact("a"); }
  static int plain(MethodHandle h) throws Throwable { return (int) h.invoke(1, 2L); }
  static void set(NullHandle o) { vh.set(o, 5); }
  static boolean cas(VarHandle h, NullHandle o) { return h.compareAndSet(o, 1, 2); }
  interface Run { void run() throws Throwable; }
  static void show(String what, Run r) {
    String first = null;
    for (int i = 0; i < 150; i++) {  // desktop Java's first compiler has other words again, and may not come back: before it begins
      String s;
      try { r.run(); s = "nothing thrown"; } catch (Throwable t) { StackTraceElement e = t.getStackTrace()[0]; s = t.getClass().getName() + ": " + t.getMessage() + " at " + e.getClassName() + "." + e.getMethodName(); }
      if (!s.equals(first)) System.out.println(what + ": " + s);
      first = s;
    }
  }
  public static void main(String[] a) {
    show("invokeExact", NullHandle::exact);
    show("invoke", () -> plain(null));
    show("VarHandle.set", () -> set(new NullHandle()));
    show("VarHandle.compareAndSet", () -> cas(null, new NullHandle()));
  }
}
