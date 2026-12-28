// needs: network
import java.net.*;
import java.util.*;

public class Addresses {
  public static void main(String[] args) throws Exception {
    System.out.println(InetAddress.getByName("localhost").isLoopbackAddress());
    System.out.println(Arrays.stream(InetAddress.getAllByName("localhost")).anyMatch(a -> a instanceof Inet4Address));
    System.out.println(InetAddress.getByName("10.1.2.3").getHostAddress() + " " + InetAddress.getByName("10.1.2.3").isSiteLocalAddress());
    System.out.println(InetAddress.getByName("::1").getHostAddress() + " " + InetAddress.getByName("fe80::1").isLinkLocalAddress());
    System.out.println(InetAddress.getByAddress(new byte[] {8, 8, 4, 4}).toString());
    try { InetAddress.getByName("nothing.invalid"); } catch (UnknownHostException e) { System.out.println("unknown host"); }
    System.out.println(InetAddress.getLocalHost().getHostAddress().length() > 0);
    URI u = URI.create("http://user@h.example:8/a%20b?q=1#f"); System.out.println(u.getHost() + " " + u.getPort() + " " + u.getPath() + " " + u.getQuery() + " " + u.getFragment() + " " + u.resolve("../c"));
    URL url = u.toURL(); System.out.println(url.getProtocol() + " " + url.getAuthority());
    System.out.println(URLEncoder.encode("a b&c", "UTF-8") + " " + URLDecoder.decode("a+b%26c", "UTF-8"));
    System.out.println(new InetSocketAddress("127.0.0.1", 80).toString() + " " + InetSocketAddress.createUnresolved("x.y", 1).isUnresolved());
  }
}
