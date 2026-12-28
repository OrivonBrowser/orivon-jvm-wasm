// needs: network
import java.net.*;
import java.nio.*;
import java.nio.channels.*;

public class DatagramChannels {
  public static void main(String[] args) throws Exception {
    try (DatagramChannel a = DatagramChannel.open().bind(new InetSocketAddress("127.0.0.1", 0)); DatagramChannel b = DatagramChannel.open().bind(new InetSocketAddress("127.0.0.1", 0)); Selector sel = Selector.open()) {
      b.configureBlocking(false); b.register(sel, SelectionKey.OP_READ); System.out.println(b.receive(ByteBuffer.allocate(10)));
      System.out.println(a.send(ByteBuffer.wrap("dg".getBytes()), b.getLocalAddress())); System.out.println(sel.select(5000));
      ByteBuffer r = ByteBuffer.allocate(10); SocketAddress from = b.receive(r); System.out.println(from.equals(a.getLocalAddress()) + " " + r.position());
      a.connect(b.getLocalAddress()); b.connect(a.getLocalAddress()); System.out.println(a.write(ByteBuffer.wrap(new byte[5]))); sel.selectedKeys().clear(); sel.select(5000); r.clear(); System.out.println(b.read(r));
    }
  }
}
