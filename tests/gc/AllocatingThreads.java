// vm: -Xmx128m
// timeout: 180
import java.util.*;

public class AllocatingThreads {
  public static void main(String[] args) throws Exception {
    long[] got = new long[8]; Thread[] t = new Thread[8];
    for (int i = 0; i < 8; i++) { int me = i; t[i] = new Thread(() -> { List<int[]> l = new ArrayList<>(); for (int k = 0; k < 20000; k++) { int[] a = new int[256]; a[0] = k; l.add(a); if (l.size() > 100) l.remove(0); } long s = 0; for (int[] a : l) s += a[0]; got[me] = s; }); t[i].start(); }
    for (int i = 0; i < 20; i++) System.gc();
    for (Thread x : t) x.join();
    System.out.println(Arrays.toString(got));
  }
}
