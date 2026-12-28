import java.nio.channels.*;
import java.nio.file.*;
import static java.nio.file.StandardOpenOption.*;

public class FileLocks {
  public static void main(String[] args) throws Exception {
    Path p = Path.of("lock.bin");
    try (FileChannel a = FileChannel.open(p, CREATE, READ, WRITE); FileChannel b = FileChannel.open(p, READ, WRITE)) {
      FileLock l = a.lock(); System.out.println(l.isValid() + " " + l.isShared());
      try { b.tryLock(); System.out.println("locked twice"); } catch (OverlappingFileLockException e) { System.out.println("overlap"); }
      l.release(); System.out.println(l.isValid());
      FileLock x = a.tryLock(0, 10, false), y = b.tryLock(10, 10, false); System.out.println((x != null) + " " + (y != null)); x.release(); y.release();
      FileLock s = a.lock(0, Long.MAX_VALUE, true); System.out.println(s.isShared()); s.close();
    }
  }
}
