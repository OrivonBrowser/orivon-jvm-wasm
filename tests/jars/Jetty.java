// needs: network
// jars: jetty-server-12.0.42.jar jetty-http-12.0.42.jar jetty-io-12.0.42.jar jetty-util-12.0.42.jar slf4j-api-2.0.20.jar
// vm: -Dslf4j.internal.verbosity=ERROR
// release: 17
// timeout: 180
import java.net.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import org.eclipse.jetty.server.*;
import org.eclipse.jetty.util.Callback;

public class Jetty {
  public static void main(String[] args) throws Exception {
    Server s = new Server(); ServerConnector c = new ServerConnector(s); c.setHost("127.0.0.1"); s.addConnector(c);
    s.setHandler(new Handler.Abstract() {
      public boolean handle(Request q, Response r, Callback done) { r.getHeaders().put("Content-Type", "text/plain"); r.write(true, ByteBuffer.wrap(("jetty " + Request.getPathInContext(q)).getBytes()), done); return true; }
    });
    s.start(); HttpClient h = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).proxy(HttpClient.Builder.NO_PROXY).build();
    for (int i = 0; i < 10; i++) { var r = h.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + c.getLocalPort() + "/p" + i)).build(), HttpResponse.BodyHandlers.ofString()); System.out.println(r.statusCode() + " " + r.body()); }
    s.stop(); System.out.println("stopped");
  }
}
