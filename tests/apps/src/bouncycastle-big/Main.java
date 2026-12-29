import org.bouncycastle.jce.provider.BouncyCastleProvider;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import javax.crypto.*;
import javax.crypto.spec.*;
public class Main {
    public static void main(String[] a) throws Exception {
        Security.addProvider(new BouncyCastleProvider());
        byte[] data = new byte[2_000_000]; for (int i = 0; i < data.length; i++) data[i] = (byte) (i * 31);
        for (String d : new String[] {"SHA-256", "SHA-512", "SHA3-256", "BLAKE2B-256", "SM3", "RIPEMD160", "WHIRLPOOL"})
            System.out.println(d + " " + java.util.HexFormat.of().formatHex(MessageDigest.getInstance(d, "BC").digest(data), 0, 8));
        var key = new SecretKeySpec(new byte[32], "AES");
        for (String t : new String[] {"AES/GCM/NoPadding", "AES/CBC/PKCS5Padding", "ChaCha20-Poly1305"}) {
            var c = Cipher.getInstance(t, "BC");
            var k = t.startsWith("ChaCha") ? new SecretKeySpec(new byte[32], "ChaCha20") : key;
            c.init(Cipher.ENCRYPT_MODE, k, new IvParameterSpec(new byte[t.contains("CBC") ? 16 : 12]));
            var e = c.doFinal(data);
            c.init(Cipher.DECRYPT_MODE, k, new IvParameterSpec(new byte[t.contains("CBC") ? 16 : 12]));
            System.out.println(t + " " + e.length + " " + java.util.Arrays.equals(c.doFinal(e), data));
        }
        for (String[] s : new String[][] {{"Ed25519", "Ed25519"}, {"EC", "SHA256withECDSA"}, {"RSA", "SHA256withRSA"}, {"ML-DSA-65", "ML-DSA-65"}, {"SLH-DSA-SHA2-128F", "SLH-DSA-SHA2-128F"}}) {
            var g = KeyPairGenerator.getInstance(s[0], "BC");
            if (s[0].equals("EC")) g.initialize(new ECGenParameterSpec("secp256k1"));
            if (s[0].equals("RSA")) g.initialize(2048);
            var kp = g.generateKeyPair();
            boolean all = true;
            for (int i = 0; i < 10; i++) { var sig = Signature.getInstance(s[1], "BC"); sig.initSign(kp.getPrivate()); sig.update(data, 0, 1000 + i); var b = sig.sign(); sig.initVerify(kp.getPublic()); sig.update(data, 0, 1000 + i); all &= sig.verify(b); }
            System.out.println(s[0] + " " + all);
        }
        var f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256", "BC");
        System.out.println(java.util.HexFormat.of().formatHex(f.generateSecret(new PBEKeySpec("pw".toCharArray(), new byte[8], 100000, 128)).getEncoded()));
        System.out.println(java.util.HexFormat.of().formatHex(org.bouncycastle.crypto.generators.SCrypt.generate("pw".getBytes(), "salt".getBytes(), 16384, 8, 1, 16)));
    }
}
