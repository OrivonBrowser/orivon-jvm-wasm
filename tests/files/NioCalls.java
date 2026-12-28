import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;
import java.util.stream.*;
import static java.nio.file.StandardOpenOption.*;

// The calls of java.nio.file that the other programs of this area leave out, each printing what it answered.
public class NioCalls {
  interface Ask { Object get() throws Exception; }
  static void say(String what, Ask a) {
    try { System.out.println(what + ": " + a.get()); } catch (Exception e) { System.out.println(what + ": " + e.getClass().getSimpleName()); }
  }
  public static void main(String[] args) throws Exception {
    Path d = Path.of("nio").toAbsolutePath(); Files.createDirectory(d); Path f = d.resolve("f"); Files.writeString(f, "hello");
    say("store type", () -> Files.getFileStore(d).getTotalSpace() > 0 && Files.getFileStore(d).getUsableSpace() > 0);
    say("store readonly", () -> Files.getFileStore(d).isReadOnly());
    say("roots", () -> FileSystems.getDefault().getRootDirectories());
    say("separator", () -> FileSystems.getDefault().getSeparator());
    say("views", () -> new TreeSet<>(FileSystems.getDefault().supportedFileAttributeViews()).containsAll(List.of("basic", "posix", "unix", "owner", "user")));
    say("basic", () -> new TreeSet<>(Files.readAttributes(f, "basic:size,isRegularFile,isDirectory").keySet()));
    say("unix ino", () -> (long) Files.getAttribute(f, "unix:ino") > 0);
    say("unix nlink", () -> Files.getAttribute(f, "unix:nlink"));
    say("unix mode", () -> { Files.setPosixFilePermissions(f, PosixFilePermissions.fromString("rw-r-----")); return Integer.toOctalString((int) Files.getAttribute(f, "unix:mode")); });
    say("set attribute", () -> { Files.setAttribute(f, "basic:lastModifiedTime", FileTime.fromMillis(1000000000000L)); return Files.getLastModifiedTime(f); });
    say("creation", () -> Files.readAttributes(f, BasicFileAttributes.class).creationTime() != null);
    say("file key", () -> Files.readAttributes(f, BasicFileAttributes.class).fileKey() != null);
    say("owner", () -> Files.getOwner(f).getName().length() > 0);
    say("set owner", () -> { Files.setOwner(f, Files.getOwner(f)); return "ok"; });
    say("lookup", () -> f.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByName("root").getName());
    say("user attr", () -> { var v = Files.getFileAttributeView(f, UserDefinedFileAttributeView.class); v.write("k", ByteBuffer.wrap("v".getBytes())); ByteBuffer b = ByteBuffer.allocate(v.size("k")); v.read("k", b); var l = v.list(); v.delete("k"); return l + " " + new String(b.array()) + " " + v.list(); });
    say("readable", () -> Files.isReadable(f) + " " + Files.isWritable(f) + " " + Files.isExecutable(f));
    say("hidden", () -> Files.isHidden(f) + " " + Files.isHidden(Files.createFile(d.resolve(".h"))));
    say("symlink", () -> { Path l = Files.createSymbolicLink(d.resolve("l"), Path.of("f")); return Files.isSymbolicLink(l) + " " + Files.readSymbolicLink(l) + " " + Files.readString(l) + " " + l.toRealPath().getFileName(); });
    say("hard link", () -> { Path h = Files.createLink(d.resolve("h"), f); Files.writeString(f, "changed"); return Files.readString(h) + " " + Files.getAttribute(h, "unix:nlink") + " " + Files.isSameFile(h, f); });
    say("temp", () -> Files.createTempFile(d, "p", ".s").getFileName().toString().endsWith(".s"));
    say("temp dir", () -> Files.isDirectory(Files.createTempDirectory(d, "td")));
    say("glob", () -> { try (var s = Files.newDirectoryStream(d, "*.s")) { int n = 0; for (var p : s) n++; return n; } });
    say("matcher", () -> d.getFileSystem().getPathMatcher("regex:.*/f").matches(f));
    say("find", () -> { try (var s = Files.find(d, 3, (p, a) -> a.isSymbolicLink())) { return s.map(p -> p.getFileName().toString()).toList(); } });
    say("secure stream", () -> { try (var s = Files.newDirectoryStream(d)) { if (!(s instanceof SecureDirectoryStream<Path> sec)) return "plain"; try (var c = sec.newByteChannel(Path.of("sec"), Set.of(CREATE, WRITE))) { c.write(ByteBuffer.wrap(new byte[3])); } sec.move(Path.of("sec"), sec, Path.of("sec2")); long n = sec.getFileAttributeView(Path.of("sec2"), BasicFileAttributeView.class).readAttributes().size(); sec.deleteFile(Path.of("sec2")); return "secure " + n; } });
    say("sparse", () -> { try (var c = FileChannel.open(d.resolve("sp"), CREATE_NEW, SPARSE, WRITE)) { c.write(ByteBuffer.wrap(new byte[]{1}), 1_000_000); return c.size(); } });
    say("sync", () -> { try (var c = FileChannel.open(d.resolve("sy"), CREATE, WRITE, SYNC, DSYNC)) { return c.write(ByteBuffer.wrap(new byte[10])); } });
    say("delete on close", () -> { try (var c = Files.newByteChannel(d.resolve("doc"), CREATE, WRITE, DELETE_ON_CLOSE)) { c.write(ByteBuffer.wrap(new byte[1])); } return Files.exists(d.resolve("doc")); });
    say("nofollow", () -> Files.newByteChannel(d.resolve("l"), Set.of(READ, LinkOption.NOFOLLOW_LINKS)));
    say("open dir", () -> Files.readAllBytes(d));
    say("random access", () -> { try (var r = new RandomAccessFile(d.resolve("ra").toFile(), "rws")) { r.writeLong(5); r.setLength(100); r.seek(0); long v = r.readLong(); r.setLength(4); return v + " " + r.length() + " " + r.getFilePointer(); } });
    say("File api", () -> { File x = d.toFile(); return (x.getFreeSpace() > 0) + " " + (x.getTotalSpace() > 0) + " " + f.toFile().setReadOnly() + " " + Files.getPosixFilePermissions(f).contains(PosixFilePermission.OWNER_WRITE) + " " + f.toFile().setWritable(true) + " " + f.toFile().setLastModified(5000) + " " + f.toFile().lastModified() + " " + f.toFile().getCanonicalFile().getName(); });
    say("zip fs", () -> { Path z = d.resolve("z.zip"); try (var fs = FileSystems.newFileSystem(java.net.URI.create("jar:" + z.toUri()), Map.of("create", "true"))) { Files.writeString(fs.getPath("/in"), "zipped"); } try (var fs = FileSystems.newFileSystem(z)) { return Files.readString(fs.getPath("/in")); } });
    say("jrt", () -> Files.size(FileSystems.getFileSystem(java.net.URI.create("jrt:/")).getPath("modules/java.base/java/lang/Object.class")) > 100);
    say("uri", () -> Path.of(f.toUri()).equals(f));
    say("proc self", () -> Files.readString(Path.of("/proc/self/status")).contains("Name:"));
    say("dev null", () -> { Files.write(Path.of("/dev/null"), new byte[10]); return Files.readAllBytes(Path.of("/dev/null")).length; });
    say("walk tree", () -> { int[] n = {0}; Files.walkFileTree(d, new SimpleFileVisitor<Path>() { public FileVisitResult visitFile(Path p, BasicFileAttributes a) throws IOException { n[0]++; Files.delete(p); return FileVisitResult.CONTINUE; } public FileVisitResult postVisitDirectory(Path p, IOException e) throws IOException { Files.delete(p); return FileVisitResult.CONTINUE; } }); return (n[0] > 5) + " " + Files.exists(d); });
  }
}
