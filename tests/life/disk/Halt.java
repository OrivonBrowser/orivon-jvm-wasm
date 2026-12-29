// Halt write <how>: four threads write files of blocks, each block forced, and say which block is safe; then the program ends by <how> (halt | exit) while they write.
// Halt check: every block that was said to be safe is there, and what is behind it is the beginning of a block, never other bytes.
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicLongArray;
import static java.nio.file.StandardOpenOption.*;

public class Halt {
  static final int SIZE = 1 << 16;

  public static void main(String[] args) throws Exception {
    if (args[0].equals("check")) {
      for (String line : Files.readAllLines(Path.of("safe"))) {
        String[] p = line.split(" ");
        byte[] all = Files.readAllBytes(Path.of("h" + p[0]));
        int wrong = 0;
        for (int i = 0; i < all.length; i++) if (all[i] != (byte) (i / SIZE + Integer.parseInt(p[0]))) wrong++;
        System.out.println("thread " + p[0] + " safe there " + (all.length >= Long.parseLong(p[1]) * SIZE) + " wrong " + wrong);
      }
      return;
    }
    AtomicLongArray safe = new AtomicLongArray(4);
    Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("hook")));
    for (int t = 0; t < 4; t++) {
      int me = t;
      Thread w = new Thread(() -> {
        try (FileChannel c = FileChannel.open(Path.of("h" + me), CREATE, TRUNCATE_EXISTING, WRITE)) {
          byte[] block = new byte[SIZE];
          for (int i = 0; i < 4000; i++) {
            java.util.Arrays.fill(block, (byte) (i + me));
            ByteBuffer b = ByteBuffer.wrap(block);
            while (b.hasRemaining()) c.write(b);
            c.force(false);
            safe.set(me, i + 1);
          }
        } catch (IOException e) { System.out.println("write " + e); }
      });
      w.setDaemon(true); w.start();
    }
    while (safe.get(0) < 40 || safe.get(1) < 40 || safe.get(2) < 40 || safe.get(3) < 40) Thread.sleep(5);
    StringBuilder s = new StringBuilder();
    for (int t = 0; t < 4; t++) s.append(t).append(' ').append(safe.get(t)).append('\n');
    Files.writeString(Path.of("safe"), s);
    System.out.println("ending");
    if (args[1].equals("halt")) Runtime.getRuntime().halt(7); else System.exit(7);
  }
}
