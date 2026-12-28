// needs: network
// timeout: 120
import com.sun.net.httpserver.*;
import java.net.*;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;

public class TwentyAtOnce {
  public static void main(String[] args) throws Exception {
    HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 50); ExecutorService es = Executors.newCachedThreadPool(); s.setExecutor(es);
    CountDownLatch all = new CountDownLatch(20);
    s.createContext("/", x -> { all.countDown(); try { all.await(60, TimeUnit.SECONDS); } catch (InterruptedException e) {} byte[] b = x.getRequestURI().getPath().substring(1).getBytes(); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    s.start(); HttpClient c = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).proxy(HttpClient.Builder.NO_PROXY).build();
    List<CompletableFuture<HttpResponse<String>>> fs = new ArrayList<>();
    for (int i = 0; i < 20; i++) fs.add(c.sendAsync(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + s.getAddress().getPort() + "/" + i)).build(), HttpResponse.BodyHandlers.ofString()));
    int sum = 0; for (var f : fs) sum += Integer.parseInt(f.get(90, TimeUnit.SECONDS).body()); System.out.println("all at once " + (all.getCount() == 0) + " " + sum);
    s.stop(0); es.shutdown();
  }
}
