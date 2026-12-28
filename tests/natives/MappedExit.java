import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;

public class MappedExit {
  // What a program stored in a mapping is in the file once it has ended, forced or not.
  public static void main(String[] args) throws Exception {
    Path f = Path.of("left");
    if (args.length > 0) { FileChannel c = FileChannel.open(f, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE); MappedByteBuffer m = c.map(FileChannel.MapMode.READ_WRITE, 0, 100000); m.put(99999, (byte) 42); if (args[0].equals("exit")) System.exit(0); return; }
    for (String how : new String[] {"return", "exit"}) {
      Files.deleteIfExists(f); int status = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-XX:-UsePerfData", "-cp", System.getProperty("java.class.path"), "MappedExit", how).inheritIO().start().waitFor();
      System.out.println(how + " " + status + " " + Files.readAllBytes(f)[99999]);
    }
  }
}
