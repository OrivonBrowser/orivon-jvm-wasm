// release: 21
// needs: network
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class VirtualSockets {
  public static void main(String[] args) throws Exception {
    AtomicInteger sum = new AtomicInteger();
    try (ServerSocket ss = new ServerSocket(0, 200, InetAddress.getLoopbackAddress()); var x = Executors.newVirtualThreadPerTaskExecutor()) {
      x.submit(() -> { for (int i = 0; i < 100; i++) { Socket s = ss.accept(); x.submit(() -> { try (s) { DataInputStream in = new DataInputStream(s.getInputStream()); DataOutputStream o = new DataOutputStream(s.getOutputStream()); for (int k = 0; k < 5; k++) o.writeInt(in.readInt() * 2); } return null; }); } return null; });
      CountDownLatch done = new CountDownLatch(100);
      for (int i = 0; i < 100; i++) { int n = i; x.submit(() -> { try (Socket c = new Socket(ss.getInetAddress(), ss.getLocalPort())) { DataInputStream in = new DataInputStream(c.getInputStream()); DataOutputStream o = new DataOutputStream(c.getOutputStream()); for (int k = 0; k < 5; k++) { o.writeInt(n); Thread.sleep(5); sum.addAndGet(in.readInt()); } } finally { done.countDown(); } return null; }); }
      System.out.println(done.await(60, TimeUnit.SECONDS)); System.out.println(sum.get());
    }
  }
}
