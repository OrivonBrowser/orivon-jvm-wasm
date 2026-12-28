// needs: network
// timeout: 120
import com.sun.net.httpserver.*;
import java.net.http.*;
import java.io.*;
import java.net.*;
import java.security.*;
import javax.net.ssl.*;

public class Https {
  static SSLContext context(String file) throws Exception {
    KeyStore ks = KeyStore.getInstance("PKCS12"); try (InputStream in = new FileInputStream(file)) { ks.load(in, "changeit".toCharArray()); }
    KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); km.init(ks, "changeit".toCharArray());
    TrustManagerFactory tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); tm.init(ks);
    SSLContext c = SSLContext.getInstance("TLS"); c.init(km.getKeyManagers(), tm.getTrustManagers(), null); return c;
  }
  public static void main(String[] args) throws Exception {
    SSLContext c = context("ec.p12");
    HttpsServer s = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0); s.setHttpsConfigurator(new HttpsConfigurator(c));
    s.createContext("/", x -> { byte[] b = ("secure " + (x instanceof HttpsExchange)).getBytes(); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); }); s.start();
    URI u = URI.create("https://localhost:" + s.getAddress().getPort() + "/");
    HttpClient h = HttpClient.newBuilder().sslContext(c).version(HttpClient.Version.HTTP_1_1).proxy(HttpClient.Builder.NO_PROXY).build();
    for (int i = 0; i < 3; i++) { HttpResponse<String> r = h.send(HttpRequest.newBuilder(u).build(), HttpResponse.BodyHandlers.ofString()); System.out.println(r.statusCode() + " " + r.body() + " " + r.sslSession().map(x -> x.getProtocol()).orElse("-")); }
    HttpsURLConnection l = (HttpsURLConnection) u.toURL().openConnection(Proxy.NO_PROXY); l.setSSLSocketFactory(c.getSocketFactory()); System.out.println(l.getResponseCode() + " " + new String(l.getInputStream().readAllBytes()));
    s.stop(0);
  }
}
