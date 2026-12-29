import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.concurrent.*;

public class ManyAppends {
  // Sixteen threads append to one file, by streams and channels: no byte is lost, however long it takes.
  public static void main(String[] args) throws Exception {
    Path f = Path.of("appended"); Files.createFile(f);
    ExecutorService pool = Executors.newFixedThreadPool(16);
    for (int i = 0; i < 16; i++) { int n = i; pool.submit(() -> {
      if (n % 2 == 0) try (OutputStream o = new FileOutputStream(f.toFile(), true)) { for (int j = 0; j < 300; j++) o.write('a' + n); }
      else try (FileChannel c = FileChannel.open(f, StandardOpenOption.APPEND)) { for (int j = 0; j < 300; j++) c.write(ByteBuffer.wrap(new byte[] {(byte) ('a' + n)})); }
      return null; }); }
    pool.shutdown(); System.out.println("ended " + pool.awaitTermination(1, TimeUnit.HOURS) + ", length " + Files.size(f));
    int[] of = new int[16]; for (byte b : Files.readAllBytes(f)) of[b - 'a']++;
    for (int n : of) System.out.print(n + " "); System.out.println();
  }
}
