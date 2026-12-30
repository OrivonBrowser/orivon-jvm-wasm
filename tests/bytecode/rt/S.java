package rt;

/** What a case changes besides its result. Each class loader of cases has its own. */
public class S {
  public static int i, count;
  public static long l;
  public static float f;
  public static double d;
  public static Object o;
  public static volatile int vi;
  public static volatile long vl;
  static long log;
  static boolean used;

  public static void log(int v) { log = log * 31 + v; used = true; }
  public static void log(long v) { log = log * 31 + v; used = true; }
  public static void log(Object v) { log = log * 31 + Sink.num(v); used = true; }
  public static int next(int v) { log(v); return v + 1; }

  /** The state goes into the answer, and is as new. */
  public static void flush(Sink s) {
    if (used || i != 0 || l != 0 || f != 0 || d != 0 || o != null || vi != 0 || vl != 0) {
      s.state(log + " " + i + " " + l + " " + f + " " + d + " " + Sink.show(o, 0) + " " + vi + " " + vl);
    }
    log = 0; used = false; i = 0; l = 0; f = 0; d = 0; o = null; vi = 0; vl = 0; count = 0;
  }
}
