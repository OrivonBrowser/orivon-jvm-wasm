// needs: network
// timeout: 120
import com.sun.net.httpserver.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;

public class Http2Upgrade {
  public static void main(String[] args) throws Exception {
    HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    s.createContext("/", x -> { byte[] b = x.getProtocol().getBytes(); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    s.start(); URI u = URI.create("http://127.0.0.1:" + s.getAddress().getPort() + "/");
    for (HttpClient.Version v : HttpClient.Version.values()) {
      if (v.name().equals("HTTP_3")) continue;
      HttpClient c = HttpClient.newBuilder().version(v).proxy(HttpClient.Builder.NO_PROXY).connectTimeout(Duration.ofSeconds(20)).build();
      HttpResponse<String> r = c.send(HttpRequest.newBuilder(u).build(), HttpResponse.BodyHandlers.ofString()); System.out.println("asked " + v + " answered " + r.version() + " " + r.body());
    }
    s.stop(0);
    try { HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build().send(HttpRequest.newBuilder(u).build(), HttpResponse.BodyHandlers.ofString()); } catch (java.net.ConnectException e) { System.out.println("refused after stop"); }
  }
}
