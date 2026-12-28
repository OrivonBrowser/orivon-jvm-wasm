import java.nio.file.*;

public class Links {
  public static void main(String[] args) throws Exception {
    Path f = Path.of("target"); Files.writeString(f, "through");
    Path s = Files.createSymbolicLink(Path.of("sym"), f); System.out.println(Files.isSymbolicLink(s) + " " + Files.readSymbolicLink(s) + " " + Files.readString(s) + " " + Files.size(s));
    System.out.println(s.toRealPath().getFileName() + " " + s.toRealPath(LinkOption.NOFOLLOW_LINKS).getFileName() + " " + Files.isSameFile(s, f));
    Path h = Files.createLink(Path.of("hard"), f); System.out.println(Files.getAttribute(h, "unix:nlink") + " " + Files.isSameFile(h, f));
    Files.delete(f); System.out.println(Files.exists(s) + " " + Files.exists(s, LinkOption.NOFOLLOW_LINKS) + " " + Files.readString(h));
    try { Files.readString(s); } catch (NoSuchFileException e) { System.out.println("dangling"); }
    Path a = Path.of("la"), b = Path.of("lb"); Files.createSymbolicLink(a, b); Files.createSymbolicLink(b, a);
    try { Files.readString(a); } catch (FileSystemException e) { System.out.println("loop"); }
  }
}
