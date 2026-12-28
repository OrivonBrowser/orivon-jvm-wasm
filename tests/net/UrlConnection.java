// needs: network
import java.io.*;
import java.net.*;

public class UrlConnection {
  public static void main(String[] args) throws Exception {
    try (ServerSocket ss = new ServerSocket(0)) {
      Thread t = new Thread(() -> { for (int i = 0; i < 3; i++) try (Socket s = ss.accept()) {
        BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream())); String first = in.readLine(), l; while (!(l = in.readLine()).isEmpty()) {}
        String status = first.contains("/missing") ? "404 Not Found" : first.contains("/moved") ? "302 Found" : "200 OK";
        s.getOutputStream().write(("HTTP/1.1 " + status + "\r\nLocation: /there\r\nContent-Length: 4\r\nConnection: close\r\n\r\nbody").getBytes());
      } catch (IOException e) {} }); t.start();
      String base = "http://127.0.0.1:" + ss.getLocalPort();
      HttpURLConnection c = (HttpURLConnection) URI.create(base + "/moved").toURL().openConnection(Proxy.NO_PROXY);
      System.out.println(c.getResponseCode() + " " + c.getURL().getPath() + " " + new String(c.getInputStream().readAllBytes()));
      c = (HttpURLConnection) URI.create(base + "/missing").toURL().openConnection(Proxy.NO_PROXY);
      System.out.println(c.getResponseCode() + " " + new String(c.getErrorStream().readAllBytes()));
      try { c.getInputStream(); } catch (FileNotFoundException e) { System.out.println("not found"); }
      t.join();
    }
  }
}
