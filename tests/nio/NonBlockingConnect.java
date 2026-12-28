// needs: network
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;

public class NonBlockingConnect {
  public static void main(String[] args) throws Exception {
    try (ServerSocketChannel ss = ServerSocketChannel.open().bind(new InetSocketAddress("127.0.0.1", 0)); Selector sel = Selector.open(); SocketChannel c = SocketChannel.open()) {
      c.configureBlocking(false); boolean now = c.connect(ss.getLocalAddress()); c.register(sel, SelectionKey.OP_CONNECT);
      if (!now) { sel.select(5000); System.out.println(c.finishConnect()); } else System.out.println(true);
      SocketChannel s = ss.accept(); ByteBuffer b = ByteBuffer.allocate(8); System.out.println(c.read(b));
      long written = 0; ByteBuffer big = ByteBuffer.allocateDirect(1 << 20); int n; while ((n = c.write(big)) > 0 && written < (256L << 20)) { written += n; big.clear(); }
      System.out.println("write would block " + (n == 0));
      s.close(); c.close();
      int port; try (ServerSocketChannel x = ServerSocketChannel.open().bind(new InetSocketAddress("127.0.0.1", 0))) { port = ((InetSocketAddress) x.getLocalAddress()).getPort(); }
      try (SocketChannel r = SocketChannel.open()) { r.configureBlocking(false); if (!r.connect(new InetSocketAddress("127.0.0.1", port))) while (!r.finishConnect()) Thread.sleep(5); System.out.println("connected to nobody"); }
      catch (ConnectException e) { System.out.println("refused"); }
      Thread t = Thread.currentThread();
      SocketChannel blocked = SocketChannel.open(ss.getLocalAddress()); ss.accept(); Thread k = new Thread(() -> { try { Thread.sleep(100); blocked.close(); } catch (Exception e) {} }); k.start();
      try { blocked.read(ByteBuffer.allocate(1)); System.out.println("read returned"); } catch (AsynchronousCloseException e) { System.out.println("closed while reading"); } k.join();
    }
  }
}
