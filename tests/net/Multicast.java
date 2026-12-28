// needs: multicast
import java.net.*;
import java.util.*;

public class Multicast {
  public static void main(String[] args) throws Exception {
    InetAddress group = InetAddress.getByName("230.1.2.3"); System.out.println(group.isMulticastAddress());
    NetworkInterface nic = null;
    for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isUp() && !n.isLoopback() && n.supportsMulticast() && n.inetAddresses().anyMatch(a -> a instanceof Inet4Address)) { nic = n; break; }
    System.out.println("interface " + (nic != null));
    try (MulticastSocket rx = new MulticastSocket(0); MulticastSocket tx = new MulticastSocket()) {
      rx.joinGroup(new InetSocketAddress(group, 0), nic); rx.setSoTimeout(5000); if (nic != null) tx.setNetworkInterface(nic); tx.setTimeToLive(1);
      tx.send(new DatagramPacket("hello".getBytes(), 5, group, rx.getLocalPort()));
      DatagramPacket p = new DatagramPacket(new byte[100], 100);
      try { rx.receive(p); System.out.println(new String(p.getData(), 0, p.getLength())); } catch (SocketTimeoutException e) { System.out.println("nothing came"); }
      rx.leaveGroup(new InetSocketAddress(group, 0), nic); System.out.println("left");
    }
  }
}
