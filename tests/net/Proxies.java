// needs: network
import java.io.*;
import java.net.*;

public class Proxies {
  public static void main(String[] args) throws Exception {
    System.setProperty("http.proxyHost", "127.0.0.1"); System.setProperty("http.proxyPort", "1"); System.setProperty("http.nonProxyHosts", "*.local");
    System.out.println(ProxySelector.getDefault().select(URI.create("http://example.com/")).get(0).type() + " " + ProxySelector.getDefault().select(URI.create("http://a.local/")).get(0).type());
    try (ServerSocket p = new ServerSocket(0)) {
      Thread t = new Thread(() -> { try (Socket s = p.accept()) {
        BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream())); String first = r.readLine(); while (!r.readLine().isEmpty()) { }
        s.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: " + first.length() + "\r\nConnection: close\r\n\r\n" + first).getBytes());
      } catch (IOException e) { System.out.println("proxy " + e); } }); t.start();
      System.setProperty("http.proxyPort", "" + p.getLocalPort());
      System.out.println(new String(URI.create("http://nowhere.invalid/x").toURL().openConnection().getInputStream().readAllBytes()));
      t.join();
    }
    int port; try (ServerSocket s = new ServerSocket(0)) { port = s.getLocalPort(); }
    try (Socket c = new Socket("127.0.0.1", port)) { System.out.println("connected"); } catch (ConnectException e) { System.out.println("refused: " + e.getMessage()); }
    try (ServerSocket a = new ServerSocket(0); ServerSocket b = new ServerSocket(a.getLocalPort())) { System.out.println("two on one port"); } catch (BindException e) { System.out.println("in use"); }
  }
}
