import java.io.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;

public class KeyStores {
  public static void main(String[] args) throws Exception {
    KeyStore in = KeyStore.getInstance("PKCS12"); try (var s = new FileInputStream("ec.p12")) { in.load(s, "changeit".toCharArray()); }
    System.out.println(Collections.list(in.aliases()) + " " + in.isKeyEntry("k")); X509Certificate c = (X509Certificate) in.getCertificate("k");
    System.out.println(c.getSubjectX500Principal() + " " + c.getSigAlgName() + " " + c.getSubjectAlternativeNames().size()); c.verify(c.getPublicKey()); c.checkValidity(); System.out.println("verified");
    Key key = in.getKey("k", "changeit".toCharArray()); System.out.println(key.getAlgorithm());
    KeyStore out = KeyStore.getInstance("PKCS12"); out.load(null, null); out.setKeyEntry("copy", key, "pw".toCharArray(), in.getCertificateChain("k")); out.setEntry("sym", new KeyStore.SecretKeyEntry(new SecretKeySpec(new byte[16], "AES")), new KeyStore.PasswordProtection("pw".toCharArray()));
    ByteArrayOutputStream b = new ByteArrayOutputStream(); out.store(b, "store".toCharArray());
    KeyStore back = KeyStore.getInstance("PKCS12"); back.load(new ByteArrayInputStream(b.toByteArray()), "store".toCharArray()); System.out.println(new TreeSet<>(Collections.list(back.aliases())) + " " + back.getKey("sym", "pw".toCharArray()).getAlgorithm() + " " + back.getKey("copy", "pw".toCharArray()).equals(key));
    try { back.load(new ByteArrayInputStream(b.toByteArray()), "wrong".toCharArray()); } catch (IOException e) { System.out.println("wrong password"); }
    System.out.println(CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(c.getEncoded())).equals(c));
    KeyStore roots = KeyStore.getInstance(new File(System.getProperty("java.home"), "lib/security/cacerts"), "changeit".toCharArray()); System.out.println(roots.size() > 20);
    System.out.println(Base64.getEncoder().encodeToString("base64 of this".getBytes()) + " " + new String(Base64.getMimeDecoder().decode("YWJj\r\nZGVm")));
  }
}
