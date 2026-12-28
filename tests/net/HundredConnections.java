// needs: network
// timeout: 120
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class HundredConnections {
  public static void main(String[] args) throws Exception {
    ExecutorService es = Executors.newCachedThreadPool();
    try (ServerSocket ss = new ServerSocket(0, 200)) {
      es.submit(() -> { for (int i = 0; i < 100; i++) { Socket s = ss.accept(); es.submit(() -> { try (s; DataInputStream in = new DataInputStream(s.getInputStream()); DataOutputStream out = new DataOutputStream(s.getOutputStream())) { out.writeInt(in.readInt() * 2); } return null; }); } return null; });
      List<Socket> open = new ArrayList<>(); for (int i = 0; i < 100; i++) open.add(new Socket("127.0.0.1", ss.getLocalPort()));
      long sum = 0; for (int i = 0; i < 100; i++) { Socket s = open.get(i); new DataOutputStream(s.getOutputStream()).writeInt(i); sum += new DataInputStream(s.getInputStream()).readInt(); s.close(); }
      System.out.println(sum);
    }
    es.shutdown(); System.out.println(es.awaitTermination(30, TimeUnit.SECONDS));
  }
}
