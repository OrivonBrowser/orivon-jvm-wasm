// needs: network
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;

public class SelectorEcho {
  public static void main(String[] args) throws Exception {
    try (Selector sel = Selector.open(); ServerSocketChannel ss = ServerSocketChannel.open()) {
      ss.bind(new InetSocketAddress("127.0.0.1", 0)); ss.configureBlocking(false); ss.register(sel, SelectionKey.OP_ACCEPT);
      System.out.println("nothing yet " + sel.selectNow() + " " + (ss.accept() == null));
      int port = ss.socket().getLocalPort(); long[] sum = new long[20]; Thread[] cs = new Thread[20];
      for (int i = 0; i < 20; i++) { int me = i; cs[i] = new Thread(() -> { try (Socket s = new Socket("127.0.0.1", port)) { byte[] d = new byte[50000]; Arrays.fill(d, (byte) 1); Thread w = new Thread(() -> { try { s.getOutputStream().write(d); s.shutdownOutput(); } catch (IOException e) {} }); w.start(); for (byte b : s.getInputStream().readAllBytes()) sum[me] += b; w.join(); } catch (Exception e) { System.out.println("client " + e); } }); cs[i].start(); }
      int closed = 0;
      while (closed < 20) {
        sel.select(10000);
        for (Iterator<SelectionKey> it = sel.selectedKeys().iterator(); it.hasNext();) {
          SelectionKey k = it.next(); it.remove();
          if (k.isAcceptable()) { SocketChannel c = ss.accept(); c.configureBlocking(false); c.register(sel, SelectionKey.OP_READ, ByteBuffer.allocate(4096)); continue; }
          SocketChannel c = (SocketChannel) k.channel(); ByteBuffer b = (ByteBuffer) k.attachment();
          if (k.isReadable()) { int n = c.read(b); if (n < 0 && b.position() == 0) { c.close(); closed++; continue; } b.flip(); k.interestOps(SelectionKey.OP_WRITE); }
          else if (k.isWritable()) { c.write(b); if (!b.hasRemaining()) { b.clear(); k.interestOps(SelectionKey.OP_READ); } }
        }
      }
      for (Thread t : cs) t.join();
      System.out.println(Arrays.stream(sum).sum());
    }
  }
}
