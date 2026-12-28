import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

public class Digests {
  public static void main(String[] args) throws Exception {
    byte[] data = new byte[100000]; for (int i = 0; i < data.length; i++) data[i] = (byte) i; HexFormat h = HexFormat.of();
    for (String a : new String[] {"MD5", "SHA-1", "SHA-224", "SHA-256", "SHA-384", "SHA-512", "SHA-512/256", "SHA3-256", "SHA3-512"}) System.out.println(a + " " + h.formatHex(MessageDigest.getInstance(a).digest(data)));
    for (String a : new String[] {"HmacSHA256", "HmacSHA512"}) { Mac m = Mac.getInstance(a); m.init(new SecretKeySpec("key".getBytes(), a)); System.out.println(a + " " + h.formatHex(m.doFinal(data))); }
    SecretKey k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec("pw".toCharArray(), "salt".getBytes(), 2000, 256)); System.out.println(h.formatHex(k.getEncoded()));
  }
}
