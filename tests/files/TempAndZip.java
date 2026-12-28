import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;

public class TempAndZip {
  public static void main(String[] args) throws Exception {
    Path t = Files.createTempDirectory("tz"), f = Files.createTempFile(t, "a", ".tmp"); System.out.println(Files.size(f) + " " + f.getParent().equals(t));
    Path z = t.resolve("a.zip").toAbsolutePath();
    try (FileSystem fs = FileSystems.newFileSystem(URI.create("jar:" + z.toUri()), Map.of("create", "true"))) {
      Files.createDirectory(fs.getPath("/dir")); Files.writeString(fs.getPath("/dir/x"), "inside zip ".repeat(1000)); Files.writeString(fs.getPath("/y"), "y");
    }
    try (FileSystem fs = FileSystems.newFileSystem(z); var w = Files.walk(fs.getPath("/"))) { System.out.println(w.map(Path::toString).sorted().toList()); System.out.println(Files.readString(fs.getPath("/dir/x")).length()); }
    try (ZipFile zf = new ZipFile(z.toFile())) { ZipEntry e = zf.getEntry("dir/x"); System.out.println(e.getSize() + " " + (e.getCompressedSize() < 200)); }
    ByteArrayOutputStream b = new ByteArrayOutputStream(); try (GZIPOutputStream g = new GZIPOutputStream(b)) { g.write(new byte[100000]); }
    System.out.println((b.size() < 200) + " " + new GZIPInputStream(new ByteArrayInputStream(b.toByteArray())).readAllBytes().length);
    Manifest m = new Manifest(); m.getMainAttributes().putValue("Manifest-Version", "1.0"); m.getMainAttributes().putValue("Main-Class", "Q");
    Path j = t.resolve("a.jar"); try (JarOutputStream o = new JarOutputStream(Files.newOutputStream(j), m)) { o.putNextEntry(new JarEntry("r.txt")); o.write('r'); }
    try (JarFile jf = new JarFile(j.toFile()); var cl = new java.net.URLClassLoader(new java.net.URL[] {j.toUri().toURL()})) { System.out.println(jf.getManifest().getMainAttributes().getValue("Main-Class") + " " + new String(cl.getResourceAsStream("r.txt").readAllBytes())); }
    CRC32 c = new CRC32(); c.update("crc".getBytes()); Adler32 a = new Adler32(); a.update("crc".getBytes()); System.out.println(c.getValue() + " " + a.getValue());
    for (Path p : List.of(z, j, f, t)) Files.delete(p);
  }
}
