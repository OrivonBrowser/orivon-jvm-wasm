// needs: multicast
import java.net.*;
import java.util.*;

public class MulticastLocal {
  // Groups that stay on the local network: 239.*, 232.*, 224.0.0.* and 224.0.1.*.
  public static void main(String[] args) throws Exception {
    NetworkInterface nic = null;
    for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isUp() && !n.isLoopback() && n.supportsMulticast() && n.inetAddresses().anyMatch(a -> a instanceof Inet4Address)) { nic = n; break; }
    System.out.println("interface " + (nic != null));
    for (String name : new String[] {"239.7.7.9", "224.0.1.77"}) {
      InetAddress group = InetAddress.getByName(name);
      try (MulticastSocket rx = new MulticastSocket(0); MulticastSocket tx = new MulticastSocket()) {
        rx.joinGroup(new InetSocketAddress(group, 0), nic); rx.setSoTimeout(5000); tx.setNetworkInterface(nic); tx.setTimeToLive(1);
        tx.send(new DatagramPacket(name.getBytes(), name.length(), group, rx.getLocalPort()));
        DatagramPacket p = new DatagramPacket(new byte[100], 100);
        try { rx.receive(p); System.out.println(new String(p.getData(), 0, p.getLength())); } catch (SocketTimeoutException e) { System.out.println("nothing came"); }
        rx.leaveGroup(new InetSocketAddress(group, 0), nic); System.out.println("left");
      }
    }
  }
}
