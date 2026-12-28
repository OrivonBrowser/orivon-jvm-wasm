// timeout: 120
import java.nio.ByteBuffer;
import java.io.*;
import java.net.*;
import java.security.*;
import javax.net.ssl.*;

public class Engine {
  static SSLContext context(String file) throws Exception {
    KeyStore ks = KeyStore.getInstance("PKCS12"); try (InputStream in = new FileInputStream(file)) { ks.load(in, "changeit".toCharArray()); }
    KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); km.init(ks, "changeit".toCharArray());
    TrustManagerFactory tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); tm.init(ks);
    SSLContext c = SSLContext.getInstance("TLS"); c.init(km.getKeyManagers(), tm.getTrustManagers(), null); return c;
  }
  public static void main(String[] args) throws Exception {
    SSLContext c = context("ec.p12");
    SSLEngine a = c.createSSLEngine("localhost", 1), b = c.createSSLEngine(); a.setUseClientMode(true); b.setUseClientMode(false);
    int n = a.getSession().getPacketBufferSize(), m = a.getSession().getApplicationBufferSize();
    ByteBuffer ab = ByteBuffer.allocate(n * 4), ba = ByteBuffer.allocate(n * 4), aIn = ByteBuffer.allocate(m * 2), bIn = ByteBuffer.allocate(m * 2);
    ByteBuffer aOut = ByteBuffer.wrap("over engines".getBytes()), bOut = ByteBuffer.wrap("back".getBytes());
    a.beginHandshake(); b.beginHandshake();
    for (int round = 0; round < 50 && (bIn.position() < 12 || aIn.position() < 4); round++) {
      a.wrap(aOut, ab); b.wrap(bOut, ba); ab.flip(); ba.flip();
      while (ab.hasRemaining() && b.unwrap(ab, bIn).bytesConsumed() > 0) tasks(b);
      while (ba.hasRemaining() && a.unwrap(ba, aIn).bytesConsumed() > 0) tasks(a);
      tasks(a); tasks(b); ab.compact(); ba.compact();
    }
    bIn.flip(); aIn.flip(); System.out.println(java.nio.charset.StandardCharsets.UTF_8.decode(bIn)); System.out.println(java.nio.charset.StandardCharsets.UTF_8.decode(aIn));
    System.out.println(a.getSession().getProtocol());
  }
  static void tasks(SSLEngine e) { Runnable r; while ((r = e.getDelegatedTask()) != null) r.run(); }
}
