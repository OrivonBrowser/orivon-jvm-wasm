// needs: network
// timeout: 120
import java.io.*;
import java.net.*;
import java.security.*;
import javax.net.ssl.*;

public class Sockets12 {
  static SSLContext context(String file) throws Exception {
    KeyStore ks = KeyStore.getInstance("PKCS12"); try (InputStream in = new FileInputStream(file)) { ks.load(in, "changeit".toCharArray()); }
    KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); km.init(ks, "changeit".toCharArray());
    TrustManagerFactory tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); tm.init(ks);
    SSLContext c = SSLContext.getInstance("TLS"); c.init(km.getKeyManagers(), tm.getTrustManagers(), null); return c;
  }
  public static void main(String[] args) throws Exception {
    for (String file : new String[] {"ec.p12", "rsa.p12"}) {
      SSLContext c = context(file);
      try (SSLServerSocket ss = (SSLServerSocket) c.getServerSocketFactory().createServerSocket(0)) {
        ss.setEnabledProtocols(new String[] {"TLSv1.2"});
        Thread t = new Thread(() -> { try (Socket s = ss.accept()) { s.getInputStream().transferTo(s.getOutputStream()); } catch (IOException e) { System.out.println("server " + e); } }); t.start();
        try (SSLSocket s = (SSLSocket) c.getSocketFactory().createSocket("localhost", ss.getLocalPort())) {
          s.startHandshake(); System.out.println(s.getSession().getProtocol() + " " + s.getSession().getCipherSuite() + " " + s.getSession().getPeerPrincipal());
          byte[] d = new byte[1 << 20]; new java.util.Random(3).nextBytes(d);
          Thread w = new Thread(() -> { try { s.getOutputStream().write(d); } catch (IOException e) { System.out.println("write " + e); } }); w.start();
          byte[] back = s.getInputStream().readNBytes(d.length); w.join(); System.out.println(java.util.Arrays.equals(d, back));
        }
        t.join();
      }
    }
  }
}
