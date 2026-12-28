import java.io.File;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.time.Instant;
import java.util.*;

public class Attributes {
  public static void main(String[] args) throws Exception {
    Path f = Files.writeString(Path.of("attr"), "abc");
    Files.setPosixFilePermissions(f, PosixFilePermissions.fromString("rw-r-----")); System.out.println(PosixFilePermissions.toString(Files.getPosixFilePermissions(f)));
    System.out.println(Files.isReadable(f) + " " + Files.isWritable(f) + " " + Files.isExecutable(f) + " " + Files.isHidden(f) + " " + Files.isHidden(Path.of(".h")));
    f.toFile().setExecutable(true); System.out.println(Files.isExecutable(f));
    Files.setLastModifiedTime(f, FileTime.from(Instant.parse("2001-02-03T04:05:06Z"))); System.out.println(Files.getLastModifiedTime(f) + " " + f.toFile().lastModified());
    BasicFileAttributes a = Files.readAttributes(f, BasicFileAttributes.class); System.out.println(a.size() + " " + a.isRegularFile() + " " + a.isOther() + " " + (a.fileKey() != null));
    PosixFileAttributes p = Files.readAttributes(f, PosixFileAttributes.class); System.out.println(p.owner().getName().length() > 0);
    System.out.println(new TreeSet<>(Files.readAttributes(f, "basic:size,isDirectory").keySet()));
    FileStore s = Files.getFileStore(f); System.out.println((s.getTotalSpace() > 0) + " " + (s.getUsableSpace() > 0) + " " + (f.toFile().getFreeSpace() > 0));
    System.out.println(new TreeSet<>(FileSystems.getDefault().supportedFileAttributeViews()).containsAll(List.of("basic", "posix", "unix")));
  }
}
