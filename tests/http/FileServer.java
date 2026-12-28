// needs: network
// release: 21
// timeout: 120
import com.sun.net.httpserver.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;

public class FileServer {
  public static void main(String[] args) throws Exception {
    Path d = Files.createTempDirectory("www").toRealPath(); Files.writeString(d.resolve("a.txt"), "file text");
    HttpServer s = SimpleFileServer.createFileServer(new InetSocketAddress("127.0.0.1", 0), d, SimpleFileServer.OutputLevel.NONE); s.start();
    HttpClient c = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).proxy(HttpClient.Builder.NO_PROXY).build();
    for (String p : new String[] {"/a.txt", "/none", "/"}) {
      HttpResponse<String> r = c.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + s.getAddress().getPort() + p)).build(), HttpResponse.BodyHandlers.ofString());
      System.out.println(p + " " + r.statusCode() + " " + r.headers().firstValue("content-type").orElse("-") + " " + r.body().contains("a.txt") + " " + r.body().equals("file text"));
    }
    s.stop(0); Files.delete(d.resolve("a.txt")); Files.delete(d);
  }
}
