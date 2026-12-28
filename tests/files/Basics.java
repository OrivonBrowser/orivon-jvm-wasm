import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardCopyOption.*;

public class Basics {
  public static void main(String[] args) throws Exception {
    Path d = Path.of("basics"); Files.createDirectories(d.resolve("a/b/c")); Path f = d.resolve("a/f.txt");
    Files.writeString(f, "one\ntwo\n"); Files.write(f, List.of("three"), StandardOpenOption.APPEND);
    System.out.println(Files.readAllLines(f) + " " + Files.size(f) + " " + Files.exists(f) + " " + Files.isDirectory(d) + " " + Files.isRegularFile(f));
    Path g = Files.copy(f, d.resolve("g.txt")); try { Files.copy(f, g); } catch (FileAlreadyExistsException e) { System.out.println("exists"); }
    Files.copy(f, g, REPLACE_EXISTING, COPY_ATTRIBUTES); System.out.println(Files.mismatch(f, g));
    Path m = Files.move(g, d.resolve("a/b/moved"), ATOMIC_MOVE); System.out.println(Files.exists(g) + " " + Files.exists(m));
    try { Files.delete(d.resolve("a")); } catch (DirectoryNotEmptyException e) { System.out.println("not empty"); }
    try { Files.readString(d.resolve("nope")); } catch (NoSuchFileException e) { System.out.println("no such " + e.getFile()); }
    System.out.println(Files.deleteIfExists(m) + " " + Files.deleteIfExists(m));
    System.out.println(d.resolve("a/../a/./f.txt").normalize() + " " + d.relativize(f) + " " + f.getFileName() + " " + f.getParent() + " " + f.getNameCount() + " " + f.toAbsolutePath().isAbsolute() + " " + f.startsWith(d) + " " + f.endsWith("f.txt"));
    System.out.println(Files.isSameFile(f, d.resolve("a/../a/f.txt")) + " " + f.toRealPath().getFileName() + " " + Files.probeContentType(f));
    Path u = d.resolve("\u00fcn\u00ef \u4e16.txt"); Files.writeString(u, "\u00e9", StandardCharsets.UTF_8); System.out.println(Files.readString(u).length() + " " + Files.size(u) + " " + u.getFileName().toString().length());
    try (BufferedWriter w = Files.newBufferedWriter(d.resolve("w"))) { for (int i = 0; i < 10000; i++) { w.write("row " + i); w.newLine(); } }
    try (var lines = Files.lines(d.resolve("w"))) { System.out.println(lines.filter(s -> s.endsWith("7")).count()); }
    try (InputStream in = Files.newInputStream(d.resolve("w"))) { System.out.println(in.skip(100) + " " + in.readNBytes(3).length + " " + (in.available() > 1000)); }
  }
}
