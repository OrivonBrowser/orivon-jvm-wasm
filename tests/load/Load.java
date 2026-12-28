// needs: network
// What this measures: 200 connections at once, 100 MB each way, 5,000 short requests in a row, a selector with 500 keys. Times go to standard error;
// an argument (conn200, bulk, bulknio, short, sel500) runs one part.
// timeout: 200
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.*;

public class Load {
  static long t0;
  static void start() { t0 = System.nanoTime(); }
  static void done(String what, String fact) { System.out.println(what + " " + fact); System.err.printf("TIME %s %.2f s%n", what, (System.nanoTime() - t0) / 1e9); }
  public static void main(String[] args) throws Exception {
    String which = args.length > 0 ? args[0] : "all";
    if (which.equals("all") || which.equals("conn200")) conn200();
    if (which.equals("all") || which.equals("bulk")) bulk(100);
    if (which.equals("all") || which.equals("bulknio")) bulknio(100);
    if (which.equals("all") || which.equals("short")) shortReq(5000);
    if (which.equals("all") || which.equals("sel500")) sel500();
  }
  static void conn200() throws Exception {
    start();
    try (ServerSocket ss = new ServerSocket(0, 250)) {
      Thread acc = new Thread(() -> { try { for (int i = 0; i < 200; i++) { Socket s = ss.accept(); new Thread(() -> { try (s) { s.getInputStream().transferTo(s.getOutputStream()); } catch (IOException e) { System.out.println("srv " + e); } }).start(); } } catch (IOException e) { System.out.println("acc " + e); } });
      acc.start();
      CountDownLatch all = new CountDownLatch(200); var ok = new java.util.concurrent.atomic.AtomicInteger(); var open = new CyclicBarrier(200);
      for (int i = 0; i < 200; i++) { new Thread(() -> { try (Socket s = new Socket("127.0.0.1", ss.getLocalPort())) { open.await(60, TimeUnit.SECONDS); byte[] d = new byte[65536]; var o = s.getOutputStream(); var in = s.getInputStream(); for (int k = 0; k < 8; k++) { o.write(d); if (in.readNBytes(d.length).length == d.length) ; else throw new IOException("short"); } ok.incrementAndGet(); } catch (Exception e) { System.out.println("cli " + e); } all.countDown(); }).start(); }
      all.await(); acc.join(); done("conn200", "ok " + ok.get());
    }
  }
  static void bulk(int mb) throws Exception {
    start();
    try (ServerSocket ss = new ServerSocket(0)) {
      Thread srv = new Thread(() -> { try (Socket s = ss.accept()) { var in = s.getInputStream(); var o = s.getOutputStream(); byte[] b = new byte[65536]; long left = mb * 1048576L; while (left > 0) { int n = in.read(b); if (n < 0) break; left -= n; } left = mb * 1048576L; while (left > 0) { o.write(b); left -= b.length; } } catch (IOException e) { System.out.println("srv " + e); } });
      srv.start();
      try (Socket c = new Socket("127.0.0.1", ss.getLocalPort())) { byte[] b = new byte[65536]; var o = c.getOutputStream(); for (long left = mb * 1048576L; left > 0; left -= b.length) o.write(b); System.err.printf("TIME bulk-up %.2f s%n", (System.nanoTime() - t0) / 1e9); long got = 0; var in = c.getInputStream(); int n; while ((n = in.read(b)) > 0) got += n; done("bulk", "got " + got); }
      srv.join();
    }
  }
  static void bulknio(int mb) throws Exception {
    start();
    try (ServerSocketChannel ss = ServerSocketChannel.open().bind(new InetSocketAddress("127.0.0.1", 0))) {
      Thread srv = new Thread(() -> { try (SocketChannel s = ss.accept()) { ByteBuffer b = ByteBuffer.allocateDirect(65536); long left = mb * 1048576L; while (left > 0) { b.clear(); int n = s.read(b); if (n < 0) break; left -= n; } left = mb * 1048576L; while (left > 0) { b.clear(); while (b.hasRemaining()) s.write(b); left -= 65536; } } catch (IOException e) { System.out.println("srv " + e); } });
      srv.start();
      try (SocketChannel c = SocketChannel.open(ss.getLocalAddress())) { ByteBuffer b = ByteBuffer.allocateDirect(65536); for (long left = mb * 1048576L; left > 0; left -= 65536) { b.clear(); while (b.hasRemaining()) c.write(b); } long got = 0; int n; b.clear(); while ((n = c.read(b)) >= 0) { got += n; b.clear(); } done("bulknio", "got " + got); }
      srv.join();
    }
  }
  static void shortReq(int total) throws Exception {
    start();
    try (ServerSocket ss = new ServerSocket(0, 100)) {
      Thread srv = new Thread(() -> { try { for (;;) { try (Socket s = ss.accept()) { int x = s.getInputStream().read(); if (x < 0) continue; s.getOutputStream().write(x + 1); } } } catch (IOException e) { } });
      srv.start(); int ok = 0;
      for (int i = 0; i < total; i++) { try (Socket c = new Socket("127.0.0.1", ss.getLocalPort())) { c.getOutputStream().write(i & 127); if (c.getInputStream().read() == (i & 127) + 1) ok++; } if (i % 1000 == 999) System.err.printf("TIME short@%d %.2f s%n", i + 1, (System.nanoTime() - t0) / 1e9); }
      done("short", "ok " + ok); ss.close(); srv.join();
    }
    File fd = new File("/proc/self/fd"); System.err.println("fds after " + (fd.list() == null ? -1 : fd.list().length));
  }
  static void sel500() throws Exception {
    start();
    Selector sel = Selector.open(); List<SocketChannel> clients = new ArrayList<>();
    try (ServerSocketChannel ss = ServerSocketChannel.open().bind(new InetSocketAddress("127.0.0.1", 0), 600)) {
      ss.configureBlocking(false); ss.register(sel, SelectionKey.OP_ACCEPT);
      for (int i = 0; i < 250; i++) { SocketChannel c = SocketChannel.open(ss.getLocalAddress()); c.configureBlocking(false); c.register(sel, SelectionKey.OP_READ, "c"); clients.add(c); SocketChannel s; while ((s = ss.accept()) == null) Thread.onSpinWait(); s.configureBlocking(false); s.register(sel, SelectionKey.OP_READ, "s"); }
      System.out.println("keys " + sel.keys().size());
      System.err.printf("TIME sel-setup %.2f s%n", (System.nanoTime() - t0) / 1e9);
      ByteBuffer b = ByteBuffer.allocate(64); int rounds = 40; long echoes = 0;
      for (int r = 0; r < rounds; r++) {
        for (SocketChannel c : clients) c.write(ByteBuffer.wrap(new byte[] {(byte) r}));
        int want = clients.size();
        while (want > 0) { sel.select(); for (var it = sel.selectedKeys().iterator(); it.hasNext();) { var k = it.next(); it.remove(); var ch = (SocketChannel) k.channel(); b.clear(); int n = ch.read(b); if (n <= 0) continue; if ("s".equals(k.attachment())) { b.flip(); ch.write(b); } else { want -= n; echoes += n; } } }
      }
      done("sel500", "echoes " + echoes);
      for (var c : clients) c.close();
    }
    sel.close();
  }
}
