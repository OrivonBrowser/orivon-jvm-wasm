import java.lang.reflect.*;
import java.util.*;

public class Proxies {
  public interface Greeter { String greet(String n); default String bye() { return "bye"; } int count(); }
  public static void main(String[] args) throws Exception {
    List<String> log = new ArrayList<>();
    InvocationHandler h = (p, m, a) -> {
      log.add(m.getName() + (a == null ? "" : Arrays.toString(a)));
      if (m.isDefault()) return InvocationHandler.invokeDefault(p, m, a);
      return switch (m.getName()) { case "greet" -> "hello " + a[0]; case "count" -> 3; case "toString" -> "a proxy"; case "hashCode" -> 1; default -> null; };
    };
    Greeter g = (Greeter) Proxy.newProxyInstance(Proxies.class.getClassLoader(), new Class<?>[] {Greeter.class}, h);
    System.out.println(g.greet("x")); System.out.println(g.count()); System.out.println(g.bye()); System.out.println(g);
    System.out.println(log);
    System.out.println(Proxy.isProxyClass(g.getClass()));
    Greeter t = (Greeter) Proxy.newProxyInstance(Proxies.class.getClassLoader(), new Class<?>[] {Greeter.class}, (p, m, a) -> { throw new java.io.IOException("checked"); });
    try { t.count(); } catch (UndeclaredThrowableException e) { System.out.println(e.getCause().getMessage()); }
  }
}
