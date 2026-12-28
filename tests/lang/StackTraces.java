import java.util.*;

public class StackTraces {
  static void c() { throw new IllegalStateException("boom"); }
  static void b() { c(); }
  static void a() { b(); }
  static class Nested { void go() { Runnable r = () -> a(); r.run(); } }
  public static void main(String[] args) {
    try { new Nested().go(); } catch (IllegalStateException e) {
      for (StackTraceElement s : e.getStackTrace()) System.out.println(s.getClassName() + "." + (s.getMethodName().startsWith("lambda$") ? "lambda" : s.getMethodName()) + ":" + s.getFileName() + ":" + s.getLineNumber());
    }
    StackWalker w = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    String first = w.walk(f -> f.map(StackWalker.StackFrame::getMethodName).findFirst().orElseThrow());
    System.out.println(first);
    System.out.println(Thread.currentThread().getStackTrace()[1].getMethodName());
  }
}
