// needs: network
// jars: javalin-6.7.0.jar kotlin-stdlib-1.9.25.jar annotations-13.0.jar jetty-server-11.0.25.jar jetty-http-11.0.25.jar jetty-io-11.0.25.jar jetty-util-11.0.25.jar jetty-security-11.0.25.jar jetty-servlet-11.0.25.jar jetty-webapp-11.0.25.jar jetty-xml-11.0.25.jar jetty-jakarta-servlet-api-5.0.2.jar websocket-jetty-server-11.0.25.jar websocket-jetty-common-11.0.25.jar websocket-jetty-api-11.0.25.jar websocket-servlet-11.0.25.jar websocket-core-common-11.0.25.jar websocket-core-server-11.0.25.jar slf4j-api-2.0.20.jar
// vm: -Dslf4j.internal.verbosity=ERROR
// release: 17
// timeout: 180
import io.javalin.Javalin;
import java.net.URI;
import java.net.http.*;
import java.util.concurrent.*;

public class JavalinServes {
  public static void main(String[] args) throws Exception {
    Javalin app = Javalin.create(c -> c.showJavalinBanner = false)
        .get("/hi/{n}", ctx -> ctx.result("javalin " + ctx.pathParam("n") + " " + ctx.queryParam("q")))
        .post("/len", ctx -> ctx.result("got " + ctx.bodyAsBytes().length))
        .ws("/echo", ws -> ws.onMessage(ctx -> ctx.send("echo " + ctx.message())))
        .start("127.0.0.1", 0);
    String base = "127.0.0.1:" + app.port();
    HttpClient h = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).proxy(HttpClient.Builder.NO_PROXY).build();
    for (int i = 0; i < 5; i++) System.out.println(h.send(HttpRequest.newBuilder(URI.create("http://" + base + "/hi/" + i + "?q=" + i)).build(), HttpResponse.BodyHandlers.ofString()).body());
    System.out.println(h.send(HttpRequest.newBuilder(URI.create("http://" + base + "/len")).POST(HttpRequest.BodyPublishers.ofByteArray(new byte[300000])).build(), HttpResponse.BodyHandlers.ofString()).body());
    CompletableFuture<String> got = new CompletableFuture<>();
    WebSocket ws = h.newWebSocketBuilder().buildAsync(URI.create("ws://" + base + "/echo"), new WebSocket.Listener() {
      public CompletionStage<?> onText(WebSocket s, CharSequence data, boolean last) { got.complete(data.toString()); return null; }
    }).get(60, TimeUnit.SECONDS);
    ws.sendText("over a websocket", true).get(60, TimeUnit.SECONDS);
    System.out.println(got.get(60, TimeUnit.SECONDS));
    ws.sendClose(WebSocket.NORMAL_CLOSURE, "").get(60, TimeUnit.SECONDS);
    app.stop();
    System.out.println("stopped");
  }
}
