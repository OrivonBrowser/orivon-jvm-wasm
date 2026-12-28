// jars: bcprov-jdk18on-1.87.jar
// timeout: 180
import java.security.*;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.crypto.generators.SCrypt;

public class BouncyCastle {
  public static void main(String[] args) throws Exception {
    Security.addProvider(new BouncyCastleProvider()); HexFormat h = HexFormat.of();
    for (String a : new String[] {"SHA256", "Keccak-256", "Whirlpool", "Blake2b-512", "RIPEMD160"}) System.out.println(a + " " + h.formatHex(MessageDigest.getInstance(a, "BC").digest("abc".getBytes())));
    System.out.println(h.formatHex(SCrypt.generate("pw".getBytes(), "salt".getBytes(), 1024, 8, 1, 32)));
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding", "BC"); c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(new byte[16], "AES"), new GCMParameterSpec(128, new byte[12])); System.out.println(h.formatHex(c.doFinal(new byte[64])));
    KeyPair k = KeyPairGenerator.getInstance("Ed25519", "BC").generateKeyPair(); Signature s = Signature.getInstance("Ed25519", "BC"); s.initSign(k.getPrivate()); s.update(new byte[] {1}); byte[] sig = s.sign(); s.initVerify(k.getPublic()); s.update(new byte[] {1}); System.out.println(s.verify(sig));
  }
}
