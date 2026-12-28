import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

public class Walk {
  public static void main(String[] args) throws Exception {
    Path d = Path.of("tree");
    for (int i = 0; i < 5; i++) { Path s = Files.createDirectories(d.resolve("d" + i + "/e")); for (int k = 0; k < 20; k++) Files.writeString(s.resolve("f" + k + (k % 2 == 0 ? ".java" : ".txt")), "x".repeat(k)); }
    try (var w = Files.walk(d)) { System.out.println(w.count()); }
    try (var w = Files.walk(d, 1)) { System.out.println(w.map(Path::toString).sorted().toList()); }
    try (var w = Files.find(d, 9, (p, a) -> a.isRegularFile() && a.size() > 17)) { System.out.println(w.count()); }
    try (var l = Files.list(d.resolve("d0/e"))) { System.out.println(l.map(p -> p.getFileName().toString()).sorted().limit(4).toList()); }
    try (var s = Files.newDirectoryStream(d.resolve("d1/e"), "f1?.java")) { List<String> n = new ArrayList<>(); s.forEach(p -> n.add(p.getFileName().toString())); Collections.sort(n); System.out.println(n); }
    PathMatcher m = d.getFileSystem().getPathMatcher("glob:**/*.{java,md}"); try (var w = Files.walk(d)) { System.out.println(w.filter(m::matches).count()); }
    int[] c = {0, 0};
    Files.walkFileTree(d, new SimpleFileVisitor<Path>() {
      public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException { Files.delete(f); c[0]++; return FileVisitResult.CONTINUE; }
      public FileVisitResult postVisitDirectory(Path x, IOException e) throws IOException { Files.delete(x); c[1]++; return FileVisitResult.CONTINUE; } });
    System.out.println(c[0] + " " + c[1] + " " + Files.exists(d));
  }
}
