// vm: -Xmx128m
import java.lang.management.*;
import java.nio.*;

public class MemoryBeans {
  public static void main(String[] args) {
    byte[] hold = new byte[8 << 20]; System.gc();
    MemoryUsage h = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage(); System.out.println((h.getUsed() >= hold.length) + " " + (h.getMax() > 0));
    long before = 0; for (GarbageCollectorMXBean g : ManagementFactory.getGarbageCollectorMXBeans()) before += g.getCollectionCount();
    System.gc(); long after = 0; for (GarbageCollectorMXBean g : ManagementFactory.getGarbageCollectorMXBeans()) after += g.getCollectionCount(); System.out.println(after > before);
    for (int i = 0; i < 200; i++) { ByteBuffer d = ByteBuffer.allocateDirect(1 << 20); d.putInt(0, i); if (d.getInt(0) != i) throw new AssertionError(); }
    System.out.println("direct ok");
  }
}
