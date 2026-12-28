// needs: network
import java.io.*;
import java.net.*;

public class Timeouts {
  public static void main(String[] args) throws Exception {
    try (ServerSocket ss = new ServerSocket(0)) {
      ss.setSoTimeout(100);
      try { ss.accept(); } catch (SocketTimeoutException e) { System.out.println("accept timed out"); }
      try (Socket c = new Socket("127.0.0.1", ss.getLocalPort()); Socket s = ss.accept()) {
        c.setSoTimeout(100); long b = System.nanoTime();
        try { c.getInputStream().read(); } catch (SocketTimeoutException e) { System.out.println("read timed out " + ((System.nanoTime() - b) >= 90_000_000L)); }
        s.getOutputStream().write(7); System.out.println(c.getInputStream().read());
        Thread t = new Thread(() -> { try { c.setSoTimeout(0); c.getInputStream().read(); System.out.println("read returned"); } catch (IOException e) { System.out.println("read ended by close: " + e.getClass().getSimpleName()); } }); t.start(); Thread.sleep(100); c.close(); t.join(10000);
      }
      Thread a = new Thread(() -> { try { ss.setSoTimeout(0); ss.accept(); } catch (IOException e) { System.out.println("accept ended by close: " + e.getClass().getSimpleName()); } }); a.start(); Thread.sleep(100); ss.close(); a.join(10000);
    }
    int port; try (ServerSocket ss = new ServerSocket(0)) { port = ss.getLocalPort(); }
    try (Socket c = new Socket()) { c.connect(new InetSocketAddress("127.0.0.1", port), 2000); } catch (ConnectException e) { System.out.println("refused"); }
    try (ServerSocket a = new ServerSocket(0)) { try (ServerSocket b = new ServerSocket(a.getLocalPort())) { System.out.println("bound twice"); } catch (BindException e) { System.out.println("in use"); } }
  }
}
