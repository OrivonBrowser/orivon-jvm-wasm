// needs: network
import java.net.*;
import java.util.*;

public class Interfaces {
  public static void main(String[] args) throws Exception {
    List<NetworkInterface> all = Collections.list(NetworkInterface.getNetworkInterfaces());
    System.out.println("some " + !all.isEmpty());
    NetworkInterface lo = all.stream().filter(n -> { try { return n.isLoopback(); } catch (Exception e) { return false; } }).findFirst().orElse(null);
    System.out.println(lo != null && lo.isUp());
    System.out.println(lo.inetAddresses().anyMatch(a -> a.getHostAddress().equals("127.0.0.1")));
    System.out.println(NetworkInterface.getByName(lo.getName()).equals(lo));
    System.out.println(NetworkInterface.getByInetAddress(InetAddress.getByName("127.0.0.1")).getName().equals(lo.getName()));
    System.out.println(lo.getIndex() > 0);
    System.out.println(lo.getMTU() > 500);
  }
}
