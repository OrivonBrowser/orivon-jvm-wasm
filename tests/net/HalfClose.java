// needs: network
import java.io.*;
import java.net.*;

public class HalfClose {
  public static void main(String[] args) throws Exception {
    try (ServerSocket ss = new ServerSocket(0)) {
      Thread server = new Thread(() -> { try (Socket s = ss.accept()) {
        BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream())); String l; int n = 0; while ((l = in.readLine()) != null) n++;
        s.getOutputStream().write(("got " + n + " lines after your end\n").getBytes());
      } catch (IOException e) { System.out.println("server " + e); } }); server.start();
      try (Socket c = new Socket("localhost", ss.getLocalPort())) {
        for (int i = 0; i < 100; i++) c.getOutputStream().write("x\n".getBytes());
        c.shutdownOutput();
        try { c.getOutputStream().write(1); } catch (IOException e) { System.out.println("write after shutdown rejected"); }
        System.out.print(new String(c.getInputStream().readAllBytes()));
      }
      server.join();
    }
    try (ServerSocket ss = new ServerSocket(0); Socket c = new Socket("127.0.0.1", ss.getLocalPort()); Socket s = ss.accept()) {
      InputStream in = c.getInputStream(); c.shutdownInput(); System.out.println(c.isInputShutdown() + " " + in.read());
      s.close(); Thread.sleep(50); System.out.println(s.isClosed() + " " + c.isClosed());
    }
  }
}
