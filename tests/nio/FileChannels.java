import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.zip.CRC32C;
import static java.nio.file.StandardOpenOption.*;

public class FileChannels {
  public static void main(String[] args) throws Exception {
    Path a = Path.of("a.bin"), b = Path.of("b.bin");
    try (FileChannel c = FileChannel.open(a, CREATE, READ, WRITE, TRUNCATE_EXISTING)) {
      ByteBuffer x = ByteBuffer.allocate(100000); for (int i = 0; i < x.capacity(); i++) x.put(i, (byte) (i * 7));
      System.out.println(c.write(x) + " " + c.position() + " " + c.size());
      c.position(10); ByteBuffer r = ByteBuffer.allocate(4); c.read(r); System.out.println(r.get(0) + " " + r.get(3));
      System.out.println(c.read(ByteBuffer.allocate(4), 200000));
      c.truncate(50000); System.out.println(c.size()); c.force(true);
      ByteBuffer[] many = {ByteBuffer.wrap("ab".getBytes()), ByteBuffer.wrap("cd".getBytes())}; c.position(c.size()); System.out.println(c.write(many));
      try (FileChannel d = FileChannel.open(b, CREATE, WRITE, TRUNCATE_EXISTING)) { System.out.println(c.transferTo(0, c.size(), d) + " " + d.transferFrom(c.position(0), d.size(), 100)); System.out.println(d.size()); }
      MappedByteBuffer m = c.map(FileChannel.MapMode.READ_WRITE, 0, 60000); System.out.println(c.size() + " " + m.get(10)); m.put(0, (byte) 99); m.putLong(59000, 0x0102030405060708L); m.force();
      MappedByteBuffer ro = c.map(FileChannel.MapMode.READ_ONLY, 4096, 100); System.out.println(ro.get(0));
      try { ro.put(0, (byte) 1); } catch (ReadOnlyBufferException e) { System.out.println("read only"); }
      MappedByteBuffer priv = c.map(FileChannel.MapMode.PRIVATE, 0, 10); priv.put(1, (byte) 55);
    }
    byte[] all = Files.readAllBytes(a); CRC32C crc = new CRC32C(); crc.update(all); System.out.println(all.length + " " + all[0] + " " + all[1] + " " + all[59007] + " " + crc.getValue());
    try (FileChannel c = FileChannel.open(a, APPEND)) { c.write(ByteBuffer.wrap(new byte[5])); System.out.println(c.size()); }
    try (FileChannel c = FileChannel.open(a, CREATE_NEW, WRITE)) {} catch (FileAlreadyExistsException e) { System.out.println("exists"); }
  }
}
