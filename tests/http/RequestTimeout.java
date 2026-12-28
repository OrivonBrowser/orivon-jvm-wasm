// needs: network
// timeout: 120
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.*;

public class RequestTimeout {
  public static void main(String[] args) throws Exception {
    try (ServerSocket silent = new ServerSocket(0)) {
      HttpClient c = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).version(HttpClient.Version.HTTP_1_1).build();
      URI u = URI.create("http://127.0.0.1:" + silent.getLocalPort() + "/");
      try { c.send(HttpRequest.newBuilder(u).timeout(Duration.ofMillis(300)).build(), HttpResponse.BodyHandlers.ofString()); } catch (HttpTimeoutException e) { System.out.println("timed out"); }
      CompletableFuture<?> f = c.sendAsync(HttpRequest.newBuilder(u).build(), HttpResponse.BodyHandlers.ofString()); Thread.sleep(100); f.cancel(true); try { f.get(20, TimeUnit.SECONDS); System.out.println("answered"); } catch (CancellationException | ExecutionException e) { System.out.println("cancelled"); }
    }
  }
}
