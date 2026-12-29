// release: 21
// timeout: 120
// args: 3000 3
// An object handed to another thread without a lock shows its final fields as the constructor left them (JLS 17.5), also when the constructor was copied
// into the code that makes the object. `FinalFields <milliseconds> <readers>`.
import java.util.concurrent.atomic.*;

public class FinalFields {
  static final class Small { final int a; Small(int a) { this.a = a; } }
  static final class Wide { final int a; final long b; final Small c; Wide(int a) { this.a = a; b = a * 3L; c = new Small(a); } }
  static final class Wrapper { final Object value; Wrapper(Object value) { this.value = value; } }
  static final int SIZE = 4096;
  static final Object[][] shared = new Object[3][SIZE];
  static volatile boolean stop;
  static final AtomicLong small = new AtomicLong(), wide = new AtomicLong(), wrapper = new AtomicLong();

  static void write(int from) {
    Object[] s = shared[0], w = shared[1], r = shared[2];
    for (int i = 0; i < SIZE; i++) { s[i] = new Small(from + i + 1); w[i] = new Wide(from + i + 1); r[i] = new Wrapper("x"); }
  }
  static void read() {
    int badSmall = 0, badWide = 0, badWrapper = 0;
    Object[] s = shared[0], w = shared[1], r = shared[2];
    for (int i = 0; i < SIZE; i++) {
      Small x = (Small) s[i]; if (x != null && x.a == 0) badSmall++;
      Wide y = (Wide) w[i]; if (y != null) { Small c = y.c; if (y.a == 0 || y.b == 0 || c == null || c.a == 0) badWide++; }
      Wrapper z = (Wrapper) r[i]; if (z != null && z.value == null) badWrapper++;
    }
    if (badSmall != 0) small.addAndGet(badSmall);
    if (badWide != 0) wide.addAndGet(badWide);
    if (badWrapper != 0) wrapper.addAndGet(badWrapper);
  }
  public static void main(String[] args) throws Exception {
    int readers = Integer.parseInt(args[1]);
    Thread[] t = new Thread[readers + 1];
    t[0] = new Thread(() -> { for (int n = 0; !stop; n = (n + SIZE) & 0xffffff) write(n); });
    for (int i = 1; i <= readers; i++) t[i] = new Thread(() -> { while (!stop) read(); });
    for (Thread x : t) x.start();
    Thread.sleep(Long.parseLong(args[0])); stop = true;
    for (Thread x : t) x.join();
    System.out.println("small " + small + ", wide " + wide + ", wrapper " + wrapper);
  }
}
