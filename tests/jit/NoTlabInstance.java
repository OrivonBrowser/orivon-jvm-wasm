// release: 27
// timeout: 120
// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:-UseTLAB -XX:+UseSerialGC -Xmx64m -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60
// Unsafe.allocateInstance with no thread-local areas, among other allocations and collections: the objects are whole, of their class and all zero.
import java.lang.reflect.Field;

public class NoTlabInstance {
  static class Rec { long a; long b; Object c; int d; Rec() { a = 7; } }
  public static void main(String[] args) throws Exception {
    Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true);
    sun.misc.Unsafe u = (sun.misc.Unsafe) f.get(null);
    Rec[] keep = new Rec[64]; long[] other = null; long sum = 0;
    for (int i = 0; i < 400000; i++) {
      Rec r = (Rec) u.allocateInstance(Rec.class);
      sum += r.a + r.b + r.d + (r.c == null ? 0 : 1) + (r.getClass() == Rec.class ? 1 : 1000);
      r.a = i; r.c = other; keep[i % 64] = r;
      if (i % 3 == 0) other = new long[8];
      other[i % 8] = i;
    }
    for (Rec r : keep) sum += r.a + (r.c == null ? 0 : ((long[]) r.c).length);
    System.out.println("sum " + sum);
  }
}
