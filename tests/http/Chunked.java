// needs: network
// timeout: 120
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.util.stream.Collectors;

public class Chunked {
  public static void main(String[] args) throws Exception {
    HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    s.createContext("/down", x -> { x.sendResponseHeaders(200, 0); try (OutputStream o = x.getResponseBody()) { for (int i = 0; i < 200; i++) { o.write(("line " + i + "\n").getBytes()); if (i % 20 == 0) o.flush(); } } });
    s.createContext("/up", x -> { long n = x.getRequestBody().transferTo(OutputStream.nullOutputStream()); byte[] b = (n + " " + x.getRequestHeaders().getFirst("Transfer-encoding")).getBytes(); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    s.createContext("/big", x -> { byte[] b = new byte[5 << 20]; for (int i = 0; i < b.length; i++) b[i] = (byte) (i % 251); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    s.start(); String base = "http://127.0.0.1:" + s.getAddress().getPort();
    HttpClient c = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).proxy(HttpClient.Builder.NO_PROXY).build();
    System.out.println(c.send(HttpRequest.newBuilder(URI.create(base + "/down")).build(), HttpResponse.BodyHandlers.ofLines()).body().collect(Collectors.toList()).stream().filter(l -> l.startsWith("line")).count());
    System.out.println(c.send(HttpRequest.newBuilder(URI.create(base + "/up")).PUT(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(new byte[300000]))).build(), HttpResponse.BodyHandlers.ofString()).body());
    byte[] big = c.send(HttpRequest.newBuilder(URI.create(base + "/big")).build(), HttpResponse.BodyHandlers.ofByteArray()).body(); long sum = 0; for (byte b : big) sum += b & 255; System.out.println(big.length + " " + sum);
    s.stop(0);
  }
}
