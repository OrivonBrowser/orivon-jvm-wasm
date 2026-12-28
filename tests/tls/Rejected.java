// needs: network
// timeout: 120
import java.io.*;
import java.net.*;
import java.security.*;
import javax.net.ssl.*;

public class Rejected {
  static SSLContext context(String file) throws Exception {
    KeyStore ks = KeyStore.getInstance("PKCS12"); try (InputStream in = new FileInputStream(file)) { ks.load(in, "changeit".toCharArray()); }
    KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); km.init(ks, "changeit".toCharArray());
    TrustManagerFactory tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); tm.init(ks);
    SSLContext c = SSLContext.getInstance("TLS"); c.init(km.getKeyManagers(), tm.getTrustManagers(), null); return c;
  }
  public static void main(String[] args) throws Exception {
    try (SSLServerSocket ss = (SSLServerSocket) context("ec.p12").getServerSocketFactory().createServerSocket(0)) {
      Thread t = new Thread(() -> { for (int i = 0; i < 2; i++) try (Socket s = ss.accept()) { s.getInputStream().read(); } catch (IOException e) {} }); t.start();
      try (SSLSocket s = (SSLSocket) SSLContext.getDefault().getSocketFactory().createSocket("localhost", ss.getLocalPort())) { s.startHandshake(); System.out.println("trusted"); }
      catch (SSLHandshakeException e) { System.out.println("unknown certificate refused"); }
      try (SSLSocket s = (SSLSocket) context("ec.p12").getSocketFactory().createSocket(InetAddress.getByAddress("other.example", new byte[] {127, 0, 0, 1}), ss.getLocalPort())) {
        SSLParameters p = s.getSSLParameters(); p.setEndpointIdentificationAlgorithm("HTTPS"); s.setSSLParameters(p); s.startHandshake(); System.out.println("name accepted");
      } catch (SSLHandshakeException e) { System.out.println("wrong name refused"); }
      t.join();
    }
    System.out.println(SSLContext.getDefault().getSupportedSSLParameters().getProtocols().length > 2);
    System.out.println(SSLContext.getDefault().getProtocol());
  }
}
