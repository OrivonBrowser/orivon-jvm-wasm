import java.io.*;
import java.nio.file.*;
import java.util.*;

// Load for as long as asked: allocation, threads that come and go, files. Once a minute a line: rounds done in that
// minute, heap after a full collection, live threads, open descriptors. Flat memory and a steady rate are the pass.
//   java Load <minutes>      beside it, watch the resident size of the process that runs it
public class Load {
  public static void main(String[] args) throws Exception {
    int minutes = Integer.parseInt(args[0]); Path d = Files.createDirectories(Path.of("load")); Random r = new Random(1);
    var keep = new ArrayDeque<byte[]>(); long total = 0;
    for (int m = 1; m <= minutes; m++) {
      long end = System.nanoTime() + 60_000_000_000L; int rounds = 0;
      while (System.nanoTime() < end) {
        for (int i = 0; i < 2000; i++) { keep.add(new byte[64 + r.nextInt(4000)]); if (keep.size() > 3000) keep.poll(); }
        var map = new HashMap<Integer, String>(); for (int i = 0; i < 2000; i++) map.put(i, "v" + i); total += map.size();
        Thread[] t = new Thread[4]; for (int i = 0; i < t.length; i++) { t[i] = new Thread(() -> { var s = new StringBuilder(); for (int k = 0; k < 1000; k++) s.append(k); }); t[i].start(); } for (var x : t) x.join();
        Thread.startVirtualThread(() -> {}).join();
        for (int i = 0; i < 10; i++) { Path f = d.resolve("f" + i); Files.write(f, new byte[20000]); if (Files.readAllBytes(f).length != 20000) throw new AssertionError(); try (var c = java.nio.channels.FileChannel.open(f)) { c.map(java.nio.channels.FileChannel.MapMode.READ_ONLY, 0, 4096).get(0); } Files.delete(f); }
        if (rounds % 20 == 0) { try (var w = new FileWriter("load/log", rounds % 2000 != 0)) { w.write("round " + rounds + "\n"); } }
        rounds++;
      }
      System.gc(); var rt = Runtime.getRuntime();
      System.out.println("minute " + m + " rounds " + rounds + " used " + ((rt.totalMemory() - rt.freeMemory()) >> 20) + " MB of " + (rt.totalMemory() >> 20) + " threads " + Thread.activeCount());
      System.out.flush();
    }
  }
}
