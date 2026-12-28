// vm: -Xmx128m
// timeout: 120
import java.util.*;

public class Garbage {
  public static void main(String[] args) {
    byte[][] keep = new byte[64][]; long total = 0, sum = 0;
    for (int i = 0; total < 300L << 20; i++) {
      byte[] b = new byte[1000 + (i % 7) * 5000]; b[0] = (byte) i; b[b.length - 1] = (byte) (i >> 8); total += b.length;
      int at = (i * 31) % 64; if (keep[at] != null) sum += keep[at][0] + keep[at][keep[at].length - 1]; if (i % 3 == 0) keep[at] = b;
    }
    System.out.println(total >= 300L << 20); System.out.println(sum);
    System.out.println(Runtime.getRuntime().maxMemory() <= 130L << 20);
  }
}
