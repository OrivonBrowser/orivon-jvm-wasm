// timeout: 120
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

public class Big {
  public static void main(String[] args) throws Exception {
    Path f = Path.of("big"); byte[] chunk = new byte[65536]; Random r = new Random(5); MessageDigest a = MessageDigest.getInstance("SHA-256");
    try (OutputStream o = Files.newOutputStream(f)) { for (int i = 0; i < 512; i++) { r.nextBytes(chunk); o.write(chunk); a.update(chunk); } }
    MessageDigest b = MessageDigest.getInstance("SHA-256"); try (InputStream in = new DigestInputStream(Files.newInputStream(f), b)) { in.transferTo(OutputStream.nullOutputStream()); }
    System.out.println(Files.size(f) + " " + MessageDigest.isEqual(a.digest(), b.digest()));
    for (int i = 0; i < 2000; i++) Files.writeString(Path.of("small" + i), "" + i);
    long sum = 0; for (int i = 0; i < 2000; i++) { sum += Long.parseLong(Files.readString(Path.of("small" + i))); Files.delete(Path.of("small" + i)); } System.out.println(sum);
    Files.delete(f);
  }
}
