// timeout: 180
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardOpenOption.*;

// File locks between two Java programs, which is what keeps two of an app from one database.
public class TwoLocks {
  static Process child(String... args) throws Exception {
    List<String> c = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-XX:-UsePerfData", "-Xmx64m", "-cp", System.getProperty("java.class.path"), "TwoLocks"));
    c.addAll(List.of(args)); ProcessBuilder b = new ProcessBuilder(c).redirectError(ProcessBuilder.Redirect.INHERIT); b.environment().remove("JAVA_TOOL_OPTIONS"); return b.start();
  }
  static String line(Process p) throws Exception { return new BufferedReader(new InputStreamReader(p.getInputStream())).readLine(); }
  public static void main(String[] args) throws Exception {
    Path f = Path.of("lock.db");
    if (args.length > 0) {
      try (FileChannel c = FileChannel.open(f, CREATE, READ, WRITE)) {
        switch (args[0]) {
          case "try" -> { FileLock l = c.tryLock(0, 10, false); System.out.println("child got " + (l != null)); }
          case "wait" -> { System.out.println("child waits"); System.out.flush(); try (FileLock l = c.lock(0, 10, false)) { System.out.println("child has it"); } }
          case "hold" -> { c.lock(); System.out.println("child holds"); System.out.flush(); System.in.read(); }
        }
      }
      return;
    }
    try (FileChannel c = FileChannel.open(f, CREATE, READ, WRITE)) {
      FileLock l = c.lock(0, 10, false);
      Process p = child("try"); System.out.println(line(p)); p.waitFor();
      p = child("wait"); var r = new BufferedReader(new InputStreamReader(p.getInputStream())); System.out.println(r.readLine());
      Thread.sleep(1500); System.out.println("still waiting " + !r.ready()); l.release(); System.out.println(r.readLine()); p.waitFor();
      p = child("hold"); System.out.println(line(p)); System.out.println("parent got " + (c.tryLock() != null));
      // A program that is ended gives its locks back.
      p.destroyForcibly().waitFor(); System.out.println("after the end " + (c.tryLock() != null));
    }
  }
}
