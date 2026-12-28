// needs: network
// timeout: 120
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.util.concurrent.Executors;

public class Basics {
  public static void main(String[] args) throws Exception {
    HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    s.createContext("/", x -> { byte[] body = (x.getRequestMethod() + " " + x.getRequestURI() + " " + new String(x.getRequestBody().readAllBytes()) + " " + x.getRequestHeaders().getFirst("X-In")).getBytes(); x.getResponseHeaders().add("X-Out", "o"); x.sendResponseHeaders(200, body.length); x.getResponseBody().write(body); x.close(); });
    s.createContext("/status", x -> { x.sendResponseHeaders(Integer.parseInt(x.getRequestURI().getQuery()), -1); x.close(); });
    s.createContext("/go", x -> { x.getResponseHeaders().add("Location", "/landed"); x.sendResponseHeaders(302, -1); x.close(); });
    s.setExecutor(Executors.newFixedThreadPool(4)); s.start();
    String base = "http://127.0.0.1:" + s.getAddress().getPort();
    HttpClient c = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).followRedirects(HttpClient.Redirect.NORMAL).proxy(HttpClient.Builder.NO_PROXY).build();
    HttpResponse<String> r = c.send(HttpRequest.newBuilder(URI.create(base + "/a?b=1")).header("X-In", "i").POST(HttpRequest.BodyPublishers.ofString("data")).build(), HttpResponse.BodyHandlers.ofString());
    System.out.println(r.statusCode() + " " + r.body() + " " + r.headers().firstValue("x-out").orElse("-") + " " + r.version());
    for (int code : new int[] {204, 404, 500}) System.out.println(c.send(HttpRequest.newBuilder(URI.create(base + "/status?" + code)).build(), HttpResponse.BodyHandlers.discarding()).statusCode());
    r = c.send(HttpRequest.newBuilder(URI.create(base + "/go")).build(), HttpResponse.BodyHandlers.ofString()); System.out.println(r.uri().getPath() + " " + r.body());
    System.out.println(c.send(HttpRequest.newBuilder(URI.create(base + "/h")).method("HEAD", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
    s.stop(0); ((java.util.concurrent.ExecutorService) s.getExecutor()).shutdown();
    System.out.println("stopped");
  }
}
