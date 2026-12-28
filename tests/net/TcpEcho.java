// needs: network
import java.io.*;
import java.net.*;
import java.util.*;

public class TcpEcho {
  public static void main(String[] args) throws Exception {
    InetAddress lo = InetAddress.getByName("127.0.0.1");
    try (ServerSocket ss = new ServerSocket(0, 50, lo)) {
      Thread server = new Thread(() -> { try (Socket s = ss.accept()) { s.getInputStream().transferTo(s.getOutputStream()); } catch (IOException e) { System.out.println("server " + e); } }); server.start();
      try (Socket c = new Socket(lo, ss.getLocalPort())) {
        System.out.println(c.isConnected() + " " + (c.getPort() == ss.getLocalPort()) + " " + c.getInetAddress().getHostAddress());
        byte[] data = new byte[1 << 20]; new Random(1).nextBytes(data);
        Thread w = new Thread(() -> { try { c.getOutputStream().write(data); c.shutdownOutput(); } catch (IOException e) { System.out.println("write " + e); } }); w.start();
        byte[] back = c.getInputStream().readAllBytes(); w.join();
        System.out.println(back.length + " " + Arrays.equals(data, back) + " " + c.isOutputShutdown() + " " + c.getInputStream().read());
      }
      server.join();
    }
  }
}
