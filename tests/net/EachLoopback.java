import java.net.*;
import java.util.*;

public class EachLoopback {
  // Every address the loopback card is said to have, and every one localhost has, can be bound and dialled: whatever this computer has of IPv4 and IPv6.
  public static void main(String[] args) throws Exception {
    Set<InetAddress> all = new LinkedHashSet<>(List.of(InetAddress.getAllByName("localhost")));
    all.add(InetAddress.getLoopbackAddress());
    for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isLoopback()) all.addAll(Collections.list(n.getInetAddresses()));
    System.out.println("some: " + !all.isEmpty());
    int bad = 0;
    for (InetAddress a : all) try (ServerSocket s = new ServerSocket(0, 5, a); Socket c = new Socket(a, s.getLocalPort()); Socket p = s.accept()) {
      c.getOutputStream().write(7); if (p.getInputStream().read() != 7) bad++;
    } catch (Exception e) { bad++; System.out.println(a + ": " + e); }
    System.out.println("refused: " + bad);
  }
}
