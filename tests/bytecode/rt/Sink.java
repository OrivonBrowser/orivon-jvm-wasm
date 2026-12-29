package rt;

import java.lang.invoke.*;
import java.util.*;

/** Takes the answers of a case and makes one number of them, or with `text` the words themselves. */
public class Sink {
  public final StringBuilder text;
  long hash;
  int vector;

  public Sink(boolean keep) { text = keep ? new StringBuilder() : null; }
  void word(String s) {
    for (int i = 0; i < s.length(); i++) hash = hash * 1099511628211L + s.charAt(i) + 1;
    hash = hash * 1099511628211L + 7;
    if (text != null) text.append("  #").append(vector).append(' ').append(s).append('\n');
  }
  public void begin(int v) { vector = v; }
  public void v() { word("void"); }
  public void r(int v) { word("I" + v); }
  public void r(long v) { word("L" + v); }
  // The bits of a NaN that arithmetic made are nobody's promise. A case about them asks for the bits itself.
  public void r(float v) { word(v != v ? "FNaN" : "F" + Integer.toHexString(Float.floatToRawIntBits(v))); }
  public void r(double v) { word(v != v ? "DNaN" : "D" + Long.toHexString(Double.doubleToRawLongBits(v))); }
  public void r(Object v) { word("A" + show(v, 0)); }
  public void t(Throwable t) { word("throws " + trace(t)); }
  public void state(String s) { word("state " + s); }

  static String clean(String s) { return s == null ? "null" : s.replaceAll("@[0-9a-f]{1,8}\\b", "@h").replaceAll("0x[0-9a-f]{6,16}", "0xh"); }
  static boolean ours(String cls, String method) { return method.matches("[bcl]\\d+v"); }

  /** Class, message and every frame up to the one that called the case, and the same of its causes. */
  static String trace(Throwable t) {
    StringBuilder s = new StringBuilder();
    for (int depth = 0; t != null && depth < 6; depth++, t = t.getCause()) {
      if (depth > 0) s.append(" | cause ");
      s.append(t.getClass().getName()).append(": ").append(clean(t.getMessage()));
      // The VM makes a few of these before it needs them, and gives those without a trace once they are used up.
      if (t instanceof OutOfMemoryError) continue;
      StackTraceElement[] e = t.getStackTrace();
      int end = 0;
      while (end < e.length && !ours(e[end].getClassName(), e[end].getMethodName())) end++;
      if (end > 60) {
        // A stack that ran over: how deep, and in which method, is nobody's promise.
        s.append(" [deep]");
        continue;
      }
      for (int i = 0; i < end; i++) s.append(" / ").append(e[i].getClassName().replaceAll("0x[0-9a-f]+", "0xh")).append('.').append(e[i].getMethodName()).append(':').append(e[i].getLineNumber());
      for (Throwable x : t.getSuppressed()) s.append(" | suppressed ").append(x.getClass().getName());
    }
    return s.toString();
  }

  public static String show(Object v, int depth) {
    if (v == null) return "null";
    if (v instanceof String || v instanceof Number || v instanceof Boolean || v instanceof Character || v instanceof Class || v instanceof MethodType) return v.getClass().getSimpleName() + " " + clean(v.toString());
    if (v instanceof Throwable t) return "Throwable " + trace(t);
    if (v instanceof MethodHandle h) return "handle " + h.type();
    if (v instanceof VarHandle h) return "varhandle " + h.varType() + h.coordinateTypes();
    Class<?> c = v.getClass();
    if (c.isArray()) {
      int n = java.lang.reflect.Array.getLength(v);
      StringBuilder s = new StringBuilder(c.getTypeName()).append(n).append('{');
      for (int i = 0; i < n && i < 40; i++) {
        Object x = java.lang.reflect.Array.get(v, i);
        if (x instanceof Float f) x = Integer.toHexString(Float.floatToRawIntBits(f));
        if (x instanceof Double d) x = Long.toHexString(Double.doubleToRawLongBits(d));
        s.append(depth > 3 ? "." : show(x, depth + 1)).append(',');
      }
      return s.append('}').toString();
    }
    if (v instanceof Show s) return "Show " + s.show();
    return c.getName();
  }
  public interface Show { String show(); }

  /** One number of an object, for a sum of what was on the stack. */
  public static long num(Object v) {
    if (v == null) return 17;
    if (v instanceof Number n) return n.longValue() + 3;
    if (v instanceof String s) return s.hashCode();
    if (v instanceof int[] a) return Arrays.hashCode(a) * 5L;
    return v.getClass().getName().hashCode();
  }
  // Too large to be copied into its caller, and a call that may collect.
  public static int far(int v) {
    int x = v;
    for (int i = 0; i < 3; i++) { x = x * 31 + i; if ((x & 1023) == 5) x ^= new int[8].length; }
    try { return Integer.parseInt("1") + x; } catch (NumberFormatException e) { return -1; }
  }
}
