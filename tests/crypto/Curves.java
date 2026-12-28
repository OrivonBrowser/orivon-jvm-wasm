// timeout: 240
import java.security.*;
import java.security.spec.*;
import java.util.*;
import javax.crypto.*;

public class Curves {
  public static void main(String[] args) throws Exception {
    for (String a : new String[] {"X25519", "X448", "ECDH", "DH"}) {
      KeyPairGenerator g = KeyPairGenerator.getInstance(a.equals("ECDH") ? "EC" : a); if (a.equals("DH")) g.initialize(2048);
      KeyPair x = g.generateKeyPair(), y = g.generateKeyPair();
      KeyAgreement p = KeyAgreement.getInstance(a), q = KeyAgreement.getInstance(a); p.init(x.getPrivate()); p.doPhase(y.getPublic(), true); q.init(y.getPrivate()); q.doPhase(x.getPublic(), true);
      System.out.println(a + " " + Arrays.equals(p.generateSecret(), q.generateSecret()));
    }
    for (String[] a : new String[][] {{"Ed25519", "Ed25519"}, {"Ed448", "Ed448"}, {"EC", "SHA256withECDSA"}, {"RSA", "SHA256withRSA"}, {"RSA", "RSASSA-PSS"}}) {
      KeyPairGenerator kg = KeyPairGenerator.getInstance(a[0]); if (a[0].equals("RSA")) kg.initialize(2048); KeyPair k = kg.generateKeyPair(); Signature s = Signature.getInstance(a[1]);
      if (a[1].equals("RSASSA-PSS")) s.setParameter(new PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1));
      s.initSign(k.getPrivate()); s.update("m".getBytes()); byte[] sig = s.sign(); s.initVerify(k.getPublic()); s.update("m".getBytes()); boolean ok = s.verify(sig); s.initVerify(k.getPublic()); s.update("n".getBytes());
      var back = KeyFactory.getInstance(k.getPublic().getAlgorithm()).generatePublic(new X509EncodedKeySpec(k.getPublic().getEncoded()));
      System.out.println(a[1] + " " + ok + " " + s.verify(sig) + " " + back.equals(k.getPublic()));
    }
    Cipher c = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding"); KeyPairGenerator rg = KeyPairGenerator.getInstance("RSA"); rg.initialize(2048); KeyPair k = rg.generateKeyPair(); c.init(Cipher.ENCRYPT_MODE, k.getPublic()); byte[] e = c.doFinal("rsa".getBytes()); c.init(Cipher.DECRYPT_MODE, k.getPrivate()); System.out.println(new String(c.doFinal(e)) + " " + e.length);
  }
}
