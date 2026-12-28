// timeout: 90
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static java.nio.file.StandardWatchEventKinds.*;

public class Watch {
  static void expect(WatchService w, String kind, String name) throws Exception {
    long end = System.nanoTime() + 30_000_000_000L;
    while (System.nanoTime() < end) {
      WatchKey k = w.poll(1, TimeUnit.SECONDS); if (k == null) continue;
      boolean seen = k.pollEvents().stream().anyMatch(e -> e.kind().name().equals(kind) && String.valueOf(e.context()).equals(name)); k.reset();
      if (seen) { System.out.println(kind + " " + name); return; }
    }
    System.out.println("never saw " + kind + " " + name);
  }
  public static void main(String[] args) throws Exception {
    Path d = Files.createTempDirectory("watch");
    try (WatchService w = d.getFileSystem().newWatchService()) {
      WatchKey k = d.register(w, ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE); System.out.println(k.isValid() + " " + (w.poll() == null));
      Files.writeString(d.resolve("f"), "1"); expect(w, "ENTRY_CREATE", "f");
      Thread.sleep(1100); Files.writeString(d.resolve("f"), "22"); expect(w, "ENTRY_MODIFY", "f");
      Files.delete(d.resolve("f")); expect(w, "ENTRY_DELETE", "f");
      k.cancel(); System.out.println(k.isValid());
    }
    Files.delete(d);
  }
}
