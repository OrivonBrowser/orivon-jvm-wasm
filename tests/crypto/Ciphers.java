import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

public class Ciphers {
  public static void main(String[] args) throws Exception {
    HexFormat h = HexFormat.of(); byte[] key = new byte[32], iv = new byte[12]; for (int i = 0; i < 32; i++) key[i] = (byte) (i * 3);
    SecretKeySpec k = new SecretKeySpec(key, "AES"); byte[] plain = "attack at dawn, and again at dusk".repeat(1000).getBytes();
    for (String mode : new String[] {"AES/GCM/NoPadding", "ChaCha20-Poly1305"}) {
      Cipher c = Cipher.getInstance(mode); Key kk = mode.startsWith("AES") ? k : new SecretKeySpec(key, "ChaCha20");
      var spec = mode.startsWith("AES") ? new GCMParameterSpec(128, iv) : new IvParameterSpec(iv);
      c.init(Cipher.ENCRYPT_MODE, kk, spec); c.updateAAD(new byte[] {1}); byte[] enc = c.doFinal(plain); System.out.println(enc.length + " " + h.formatHex(MessageDigest.getInstance("SHA-256").digest(enc)));
      iv[0] = 1; c.init(Cipher.ENCRYPT_MODE, kk, mode.startsWith("AES") ? new GCMParameterSpec(128, iv) : new IvParameterSpec(iv)); iv[0] = 0;
      c.init(Cipher.DECRYPT_MODE, kk, spec); c.updateAAD(new byte[] {1}); System.out.println(Arrays.equals(c.doFinal(enc), plain));
      enc[5] ^= 1; c.init(Cipher.DECRYPT_MODE, kk, spec); c.updateAAD(new byte[] {1}); try { c.doFinal(enc); } catch (AEADBadTagException e) { System.out.println("bad tag"); }
    }
    for (String mode : new String[] {"AES/CBC/PKCS5Padding", "AES/CTR/NoPadding", "AES/ECB/PKCS5Padding"}) {
      Cipher c = Cipher.getInstance(mode); if (mode.contains("ECB")) c.init(Cipher.ENCRYPT_MODE, k); else c.init(Cipher.ENCRYPT_MODE, k, new IvParameterSpec(new byte[16]));
      System.out.println(mode + " " + h.formatHex(c.doFinal(plain), 0, 32));
    }
    KeyGenerator g = KeyGenerator.getInstance("AES"); g.init(256); System.out.println(g.generateKey().getEncoded().length);
  }
}
