import java.io.*;
import java.nio.*;
import java.nio.channels.*;

public class SelectorWakeup {
  public static void main(String[] args) throws Exception {
    try (Selector sel = Selector.open()) {
      Thread t = new Thread(() -> { try { Thread.sleep(80); } catch (InterruptedException e) {} sel.wakeup(); }); t.start();
      System.out.println("woke " + sel.select()); t.join();
      long b = System.nanoTime(); System.out.println(sel.select(80) + " " + (System.nanoTime() - b >= 70_000_000L));
      sel.wakeup(); System.out.println(sel.select() + " returned at once");
      Pipe p = Pipe.open(); p.source().configureBlocking(false); SelectionKey k = p.source().register(sel, SelectionKey.OP_READ);
      System.out.println(sel.selectNow());
      p.sink().write(ByteBuffer.wrap(new byte[] {1, 2, 3}));
      System.out.println(sel.select(5000) + " " + k.isReadable()); sel.selectedKeys().clear();
      ByteBuffer r = ByteBuffer.allocate(10); System.out.println(p.source().read(r) + " " + p.source().read(r));
      p.sink().close(); System.out.println(sel.select(5000) + " " + p.source().read(r));
      k.cancel(); sel.selectNow(); System.out.println(sel.keys().size() + " " + k.isValid());
      Thread me = Thread.currentThread(); Thread i = new Thread(() -> { try { Thread.sleep(80); } catch (InterruptedException e) {} me.interrupt(); }); i.start();
      sel.select(); System.out.println("interrupted " + Thread.interrupted()); i.join(); p.source().close();
    }
  }
}
