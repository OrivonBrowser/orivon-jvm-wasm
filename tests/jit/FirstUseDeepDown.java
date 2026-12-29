// timeout: 120
import java.io.*;
import java.util.*;
// A recursion of d calls whose last one uses a class for the first time, for every d up to 3000.
public class FirstUseDeepDown {
  static class Small { static int made = 1; static { made++; } }
  static class Loader extends ClassLoader {
    final byte[] bytes;
    Loader(byte[] b) { super(FirstUseDeepDown.class.getClassLoader()); bytes = b; }
    @Override protected Class<?> loadClass(String n, boolean r) throws ClassNotFoundException { return n.endsWith("Small") ? defineClass(n, bytes, 0, bytes.length) : super.loadClass(n, r); }
  }
  static byte[] small;
  static int down(int d) throws Exception {
    if (d > 0) return down(d - 1) + 1;
    Class.forName("FirstUseDeepDown$Small", true, new Loader(small));
    return 0;
  }
  public static void main(String[] a) throws Exception {
    try (InputStream in = FirstUseDeepDown.class.getResourceAsStream("FirstUseDeepDown$Small.class")) { small = in.readAllBytes(); }
    for (int i = 0; i < 1000; i++) down(3);
    List<Integer> failed = new ArrayList<>();
    for (int d = 1; d <= 3000; d++) try { if (down(d) != d) System.out.println("wrong at " + d); } catch (StackOverflowError | LinkageError e) { failed.add(d); }
    System.out.println(failed.size() + " of 3000 depths fail " + failed.subList(0, Math.min(8, failed.size())));
    int most = 0;
    try { for (most = 3000; most < 100000; most += 500) down(most); } catch (StackOverflowError e) { }
    System.err.println("a depth that is too much without doubt: " + most);
  }
}
