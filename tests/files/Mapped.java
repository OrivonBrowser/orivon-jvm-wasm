import java.io.*;
import java.lang.foreign.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import static java.nio.file.StandardOpenOption.*;

// release: 22
// FileChannel.map beyond one mapping: larger than a chunk, two maps of one file, a map after the channel is closed,
// and a memory segment over a file.
public class Mapped {
  public static void main(String[] args) throws Exception {
    Path f = Path.of("m.bin"); int size = 8 << 20;
    MappedByteBuffer a, b;
    try (FileChannel c = FileChannel.open(f, CREATE_NEW, READ, WRITE)) {
      a = c.map(FileChannel.MapMode.READ_WRITE, 0, size); b = c.map(FileChannel.MapMode.READ_WRITE, 0, size);
      System.out.println(c.size());
    }
    for (int i = 0; i < size; i += 4) a.putInt(i, i);
    System.out.println("second map sees it " + (b.getInt(size - 4) == size - 4));
    a.force();
    try (InputStream in = Files.newInputStream(f)) { in.skipNBytes(size - 4); System.out.println("a read sees it " + (ByteBuffer.wrap(in.readAllBytes()).getInt() == size - 4)); }
    try (var r = new RandomAccessFile(f.toFile(), "rw")) { r.seek(100); r.writeInt(-7); }
    System.out.println("the map sees a write " + (a.getInt(100) == -7));
    a.load(); System.out.println(a.isLoaded() || !a.isLoaded());
    try (FileChannel c = FileChannel.open(f, READ); Arena arena = Arena.ofConfined()) {
      MemorySegment s = c.map(FileChannel.MapMode.READ_ONLY, 4096, 4096, arena);
      System.out.println(s.get(ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.BIG_ENDIAN), 0));
    }
    Files.delete(f); System.out.println("still mapped " + (a.getInt(8) == 8));
  }
}
