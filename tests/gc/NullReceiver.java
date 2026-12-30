// vm: -Xmn2m
import java.lang.invoke.*;
import java.util.*;

/**
 * Handles on instance methods that are given null as the receiver, and a class that lacks the method, again and again with a small young
 * generation: a collection comes while the exception is made, when the call has taken its last argument off the caller's stack already.
 */
public class NullReceiver {
  interface Named { String name(); }
  static final MethodHandle VIRTUAL, FACE, SPECIAL, FINAL;
  final String text = "t";
  final String text() { return text; }
  static {
    try {
      MethodHandles.Lookup l = MethodHandles.lookup();
      VIRTUAL = l.findVirtual(Object.class, "toString", MethodType.methodType(String.class));
      FACE = l.findVirtual(List.class, "size", MethodType.methodType(int.class));
      SPECIAL = l.findSpecial(NullReceiver.class, "own", MethodType.methodType(String.class), NullReceiver.class);
      FINAL = l.findVirtual(NullReceiver.class, "text", MethodType.methodType(String.class));
    } catch (ReflectiveOperationException e) { throw new Error(e); }
  }
  private String own() { return text; }
  interface Run { Object run() throws Throwable; }
  static void many(String what, Run r) {
    int npe = 0, other = 0; Object keep = null;
    for (int i = 0; i < 60000; i++) {
      try { r.run(); other++; } catch (NullPointerException e) { npe++; keep = e; } catch (Throwable e) { other++; }
      if (i % 1000 == 0) keep = new Object[] {keep, new int[100]};
    }
    System.out.println(what + ": " + npe + " NullPointerExceptions, " + other + " others, " + (keep != null));
  }
  public static void main(String[] a) {
    many("a virtual method", () -> (String) VIRTUAL.invokeExact((Object) null));
    many("an interface's method", () -> (int) FACE.invokeExact((List) null));
    many("a private method", () -> (String) SPECIAL.invokeExact((NullReceiver) null));
    many("a final method", () -> (String) FINAL.invokeExact((NullReceiver) null));
  }
}
