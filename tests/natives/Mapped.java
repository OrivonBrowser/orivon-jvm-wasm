import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;

public class Mapped {
  // A second program reads what the first one left in a mapping without unmapping or forcing it.
  public static void main(String[] args) throws Exception {
    Path f = Path.of("mapped");
    if (args.length > 0) { byte[] b = Files.readAllBytes(f); System.out.println("later " + b[0] + " " + b[70000] + " " + b[199999]); return; }
    try (FileChannel c = FileChannel.open(f, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
      MappedByteBuffer m = c.map(FileChannel.MapMode.READ_WRITE, 0, 200000); System.out.println(c.size() + " " + m.isDirect() + " " + m.capacity());
      m.put(0, (byte) 1); m.put(70000, (byte) 2); ByteBuffer one = ByteBuffer.allocate(1); c.read(one, 70000); System.out.println("channel sees " + one.get(0));
      try (RandomAccessFile r = new RandomAccessFile(f.toFile(), "r")) { r.seek(0); System.out.println("file sees " + r.read()); }
      try (FileInputStream in = new FileInputStream(f.toFile())) { in.skip(70000); System.out.println("stream sees " + in.read()); }
      c.write(ByteBuffer.wrap(new byte[] {9}), 5); System.out.println("mapping sees " + m.get(5));
      m.put(100001, (byte) 7); try (FileChannel to = FileChannel.open(Path.of("copy"), StandardOpenOption.CREATE, StandardOpenOption.WRITE)) { System.out.println("copied " + c.transferTo(100000, 10, to)); } System.out.println(Files.readAllBytes(Path.of("copy"))[1]);
      m.force(); MappedByteBuffer ro = c.map(FileChannel.MapMode.READ_ONLY, 65537, 10000); System.out.println("at an odd place " + ro.get(70000 - 65537)); try { ro.put(0, (byte) 1); } catch (ReadOnlyBufferException e) { System.out.println("read only"); }
      MappedByteBuffer p = c.map(FileChannel.MapMode.PRIVATE, 0, 10); p.put(1, (byte) 50); one.clear(); c.read(one, 1); System.out.println("private stays " + one.get(0));
      m.put(199999, (byte) 3);
    }
    Process p = new ProcessBuilder(ProcessHandle.current().info().command().get(), "-XX:-UsePerfData", "-cp", System.getProperty("java.class.path"), "Mapped", "read").inheritIO().redirectOutput(ProcessBuilder.Redirect.PIPE).start(); String s = new String(p.getInputStream().readAllBytes()); System.out.println("another program: " + s.startsWith("later 1 2") + " " + p.waitFor());
  }
}
