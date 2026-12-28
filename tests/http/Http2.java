// needs: network
// jars: jetty-server-12.0.42.jar jetty-http-12.0.42.jar jetty-io-12.0.42.jar jetty-util-12.0.42.jar jetty-http2-common-12.0.42.jar jetty-http2-server-12.0.42.jar jetty-http2-hpack-12.0.42.jar slf4j-api-2.0.20.jar
// vm: -Dslf4j.internal.verbosity=ERROR
// timeout: 180
import java.net.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import org.eclipse.jetty.server.*;
import org.eclipse.jetty.http2.server.HTTP2CServerConnectionFactory;
import org.eclipse.jetty.util.Callback;

public class Http2 {
  public static void main(String[] args) throws Exception {
    Server s = new Server(); HttpConfiguration conf = new HttpConfiguration();
    ServerConnector c = new ServerConnector(s, new HttpConnectionFactory(conf), new HTTP2CServerConnectionFactory(conf)); c.setHost("127.0.0.1"); s.addConnector(c);
    s.setHandler(new Handler.Abstract() {
      public boolean handle(Request q, Response r, Callback done) { r.write(true, ByteBuffer.wrap((q.getConnectionMetaData().getProtocol() + " " + Request.getPathInContext(q)).getBytes()), done); return true; }
    });
    s.start(); HttpClient h = HttpClient.newBuilder().version(HttpClient.Version.HTTP_2).proxy(HttpClient.Builder.NO_PROXY).build();
    String base = "http://127.0.0.1:" + c.getLocalPort();
    var first = h.send(HttpRequest.newBuilder(URI.create(base + "/up")).build(), HttpResponse.BodyHandlers.ofString()); System.out.println(first.version() + " " + first.body());
    List<CompletableFuture<HttpResponse<String>>> fs = new ArrayList<>();
    for (int i = 0; i < 20; i++) fs.add(h.sendAsync(HttpRequest.newBuilder(URI.create(base + "/" + i)).build(), HttpResponse.BodyHandlers.ofString()));
    for (var f : fs) { var r = f.get(60, TimeUnit.SECONDS); System.out.println(r.version() + " " + r.body()); }
    s.stop();
  }
}
