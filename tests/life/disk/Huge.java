// Huge <MiB>: a file past 4 GiB, written in order, then read and written at positions past 2^31 and 2^32, mapped there, cut and removed.
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import static java.nio.file.StandardOpenOption.*;

public class Huge {
  static long since = System.nanoTime();
  static void took(String what) { long now = System.nanoTime(); System.err.println(what + " " + (now - since) / 1_000_000 + " ms"); since = now; }
  static long word(long at) { return at * 0x9E3779B97F4A7C15L + 1; }

  public static void main(String[] args) throws IOException {
    long blocks = Long.parseLong(args[0]) / 8;
    int size = 8 << 20;
    Path path = Path.of("/tmp/huge.bin");
    ByteBuffer b = ByteBuffer.allocateDirect(size);
    try (FileChannel c = FileChannel.open(path, CREATE, TRUNCATE_EXISTING, READ, WRITE)) {
      for (long i = 0; i < blocks; i++) {
        b.clear();
        for (int k = 0; k < size; k += 4096) b.putLong(k, word(i * size + k));
        while (b.hasRemaining()) c.write(b);
      }
      System.out.println("size " + c.size() + " position " + c.position() + " length " + path.toFile().length() + " attributes " + Files.size(path));
      took("write");
      long wrong = 0, total = blocks * size;
      ByteBuffer one = ByteBuffer.allocate(8);
      for (long at = 0; at < total; at += 1_000_003L * 4096) { one.clear(); c.read(one, at); if (one.getLong(0) != word(at)) wrong++; }
      for (long at : new long[] { (1L << 31) - 4096, 1L << 31, (1L << 32) - 4096, 1L << 32, total - 4096 }) if (at >= 0 && at < total) { one.clear(); int n = c.read(one, at); if (n != 8 || one.getLong(0) != word(at)) { wrong++; System.out.println("wrong at " + at + " read " + n); } }
      System.out.println("wrong " + wrong);
      one.clear(); one.putLong(0, 42); c.write(one, total + 100);
      System.out.println("past the end " + (c.size() - total));
      try (RandomAccessFile r = new RandomAccessFile(path.toFile(), "rw")) {
        r.seek(total - 4096); System.out.println("seek " + (r.readLong() == word(total - 4096)) + " pointer " + (r.getFilePointer() - total));
        r.seek(total + 100); System.out.println("hole " + r.readLong());
      }
      MappedByteBuffer m = c.map(FileChannel.MapMode.READ_WRITE, total - size, size);
      System.out.println("mapped " + (m.getLong(0) == word(total - size)));
      m.putLong(8, 77); m.force();
      one.clear(); c.read(one, total - size + 8); System.out.println("written through the map " + one.getLong(0));
      try (InputStream in = Files.newInputStream(path)) { long skipped = 0; while (skipped < total - 4096) skipped += in.skip(total - 4096 - skipped); System.out.println("skipped " + (new DataInputStream(in).readLong() == word(total - 4096))); }
      try (OutputStream out = Files.newOutputStream(path, APPEND)) { out.write(5); }
      System.out.println("appended " + (c.size() - total));
      c.truncate(total - 3); System.out.println("cut " + (c.size() - total));
      took("positions");
    }
    System.out.println("usable " + (path.toFile().getUsableSpace() > 0));
    Files.delete(path);
    System.out.println("removed " + !Files.exists(path));
  }
}
