// needs: network
// timeout: 120
import java.io.*;
import java.net.*;
import java.security.*;
import javax.net.ssl.*;

public class MutualAuth {
  static SSLContext context(String file) throws Exception {
    KeyStore ks = KeyStore.getInstance("PKCS12"); try (InputStream in = new FileInputStream(file)) { ks.load(in, "changeit".toCharArray()); }
    KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); km.init(ks, "changeit".toCharArray());
    TrustManagerFactory tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); tm.init(ks);
    SSLContext c = SSLContext.getInstance("TLS"); c.init(km.getKeyManagers(), tm.getTrustManagers(), null); return c;
  }
  public static void main(String[] args) throws Exception {
    SSLContext c = context("ec.p12");
    try (SSLServerSocket ss = (SSLServerSocket) c.getServerSocketFactory().createServerSocket(0)) {
      ss.setNeedClientAuth(true); SSLParameters p = ss.getSSLParameters(); p.setApplicationProtocols(new String[] {"b", "a"}); ss.setSSLParameters(p);
      Thread t = new Thread(() -> { try (SSLSocket s = (SSLSocket) ss.accept()) { s.startHandshake(); System.out.println("server sees " + s.getSession().getPeerPrincipal() + " " + s.getApplicationProtocol()); s.getOutputStream().write(1); } catch (IOException e) { System.out.println("server " + e); } }); t.start();
      try (SSLSocket s = (SSLSocket) c.getSocketFactory().createSocket("127.0.0.1", ss.getLocalPort())) {
        SSLParameters q = s.getSSLParameters(); q.setApplicationProtocols(new String[] {"a", "b"}); s.setSSLParameters(q);
        int got = s.getInputStream().read(); t.join(); System.out.println("client " + got + " " + s.getApplicationProtocol());
      }
    }
  }
}
