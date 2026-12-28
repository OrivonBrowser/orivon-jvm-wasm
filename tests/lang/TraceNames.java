// A stack trace names a module of the JDK without a version, as java.base records the hashes of the others.
public class TraceNames {
  public static void main(String[] args) {
    try { new java.util.ArrayList<>().forEach(null); } catch (NullPointerException e) { System.out.println(e.getStackTrace()[0].toString().replaceAll(":\\d+", "")); }
    try { java.util.logging.Logger.getLogger("t").log(null, "x"); } catch (NullPointerException e) { for (var f : e.getStackTrace()) if (f.getClassName().startsWith("java.util.logging")) { System.out.println(f.toString().replaceAll(":\\d+", "")); break; } }
  }
}
