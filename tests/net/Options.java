// needs: network
import java.net.*;
import java.io.*;

public class Options {
  public static void main(String[] args) throws Exception {
    try (ServerSocket ss = new ServerSocket()) {
      ss.setReuseAddress(true); ss.bind(new InetSocketAddress("127.0.0.1", 0)); System.out.println(ss.getReuseAddress() + " " + ss.isBound());
      try (Socket c = new Socket("127.0.0.1", ss.getLocalPort()); Socket s = ss.accept()) {
        c.setTcpNoDelay(true); c.setKeepAlive(true); c.setSoLinger(true, 3); c.setReceiveBufferSize(32768); c.setSendBufferSize(32768); c.setOOBInline(true);
        System.out.println(c.getTcpNoDelay() + " " + c.getKeepAlive() + " " + c.getSoLinger() + " " + c.getOOBInline() + " " + (c.getReceiveBufferSize() > 0) + " " + (c.getSendBufferSize() > 0));
        System.out.println((c.getLocalPort() == s.getPort()) + " " + s.getLocalAddress().isLoopbackAddress());
        s.getOutputStream().write(new byte[] {1, 2, 3}); Thread.sleep(100); System.out.println(c.getInputStream().available());
        c.setSoLinger(true, 0); c.close(); try { s.getInputStream().read(); System.out.println("eof"); } catch (IOException e) { System.out.println("reset"); }
      }
    }
  }
}
