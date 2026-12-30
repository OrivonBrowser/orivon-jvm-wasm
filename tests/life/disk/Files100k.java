// Files100k <dirs> <per dir>: that many small files made, listed, read back, renamed and removed. Each line with "ms" goes to standard error.
import java.io.*;
import java.nio.file.*;
import java.util.stream.*;

public class Files100k {
  static long since = System.nanoTime();
  static void took(String what) { long now = System.nanoTime(); System.err.println(what + " " + (now - since) / 1_000_000 + " ms"); since = now; }

  public static void main(String[] args) throws IOException {
    int dirs = Integer.parseInt(args[0]), per = Integer.parseInt(args[1]);
    Path top = Path.of("many");
    for (int d = 0; d < dirs; d++) {
      Path dir = Files.createDirectories(top.resolve("d" + d));
      for (int f = 0; f < per; f++) Files.writeString(dir.resolve("f" + f), d + ":" + f);
    }
    took("made");
    long listed = 0;
    for (int d = 0; d < dirs; d++) try (Stream<Path> s = Files.list(top.resolve("d" + d))) { listed += s.count(); }
    System.out.println("listed " + listed);
    took("list");
    try (Stream<Path> s = Files.walk(top)) { System.out.println("walked " + s.count()); }
    took("walk");
    long right = 0;
    for (int d = 0; d < dirs; d++) for (int f = 0; f < per; f++) if (Files.readString(top.resolve("d" + d + "/f" + f)).equals(d + ":" + f)) right++;
    System.out.println("read right " + right);
    took("read");
    for (int d = 0; d < dirs; d++) for (int f = 0; f < per; f += 2) Files.move(top.resolve("d" + d + "/f" + f), top.resolve("d" + d + "/r" + f));
    took("rename");
    System.out.println("one folder of " + new File("many/d0").list().length);
    for (int d = 0; d < dirs; d++) {
      for (File f : new File("many/d" + d).listFiles()) if (!f.delete()) System.out.println("not removed " + f);
      Files.delete(top.resolve("d" + d));
    }
    Files.delete(top);
    System.out.println("gone " + !Files.exists(top));
    took("remove");
  }
}
