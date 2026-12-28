// vm: -Xmx96m
// timeout: 120
import java.util.*;

public class OutOfMemory {
  public static void main(String[] args) {
    for (int round = 0; round < 2; round++) {
      List<long[]> hold = new ArrayList<>();
      try { for (;;) hold.add(new long[128 * 1024]); }
      catch (OutOfMemoryError e) { int n = hold.size(); hold.clear(); System.out.println(e.getMessage() + " " + (n > 20 && n < 96)); }
    }
    try { int[] big = new int[Integer.MAX_VALUE - 1]; System.out.println(big.length); }
    catch (OutOfMemoryError e) { System.out.println(e.getMessage()); }
    System.out.println("alive " + new byte[1 << 20].length);
  }
}
