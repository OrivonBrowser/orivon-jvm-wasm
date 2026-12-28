// needs: network
import java.net.*;
import java.util.*;

public class Datagrams {
  public static void main(String[] args) throws Exception {
    InetAddress lo = InetAddress.getByName("127.0.0.1");
    try (DatagramSocket a = new DatagramSocket(0, lo); DatagramSocket b = new DatagramSocket(0, lo)) {
      for (int n : new int[] {0, 1, 1400, 9000}) {
        byte[] d = new byte[n]; Arrays.fill(d, (byte) n); a.send(new DatagramPacket(d, n, lo, b.getLocalPort()));
        DatagramPacket p = new DatagramPacket(new byte[65536], 65536); b.receive(p); System.out.println(p.getLength() + " " + (p.getPort() == a.getLocalPort()) + " " + p.getAddress().getHostAddress());
      }
      a.send(new DatagramPacket(new byte[100], 100, lo, b.getLocalPort())); DatagramPacket small = new DatagramPacket(new byte[10], 10); b.receive(small); System.out.println("truncated to " + small.getLength());
      b.setSoTimeout(100); try { b.receive(small); } catch (SocketTimeoutException e) { System.out.println("timed out"); }
      a.connect(lo, b.getLocalPort()); System.out.println(a.isConnected()); a.send(new DatagramPacket(new byte[3], 3)); DatagramPacket p = new DatagramPacket(new byte[64], 64); b.receive(p); System.out.println(p.getLength());
      a.disconnect(); System.out.println(a.isConnected());
      a.setBroadcast(true); System.out.println(a.getBroadcast());
    }
  }
}
