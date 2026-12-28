import java.util.*;

public class ClassInit {
  static class Lazy { static { System.out.println("init Lazy"); } static final String K = "const"; static int x = 1; }
  static class Bad { static int y; static { if (y == 0) throw new RuntimeException("nope"); } static void touch() {} }
  static class Base { Base() { System.out.println("Base sees " + name()); } String name() { return "base"; } }
  static class Sub extends Base { String n = "sub"; @Override String name() { return n; } }
  public static void main(String[] args) throws Exception {
    System.out.println(Lazy.K); System.out.println("before"); System.out.println(Lazy.x);
    try { Bad.touch(); } catch (ExceptionInInitializerError e) { System.out.println("EIIE " + e.getCause().getMessage()); }
    try { Bad.touch(); } catch (NoClassDefFoundError e) { System.out.println("NCDFE " + e.getMessage()); }
    new Sub();
    ClassLoader l = new ClassLoader(ClassInit.class.getClassLoader()) {};
    System.out.println(l.loadClass("ClassInit$Lazy") == Lazy.class);
    System.out.println(ClassInit.class.getResource("ClassInit.class").getProtocol());
    System.out.println(ServiceLoader.load(java.nio.file.spi.FileSystemProvider.class).stream().map(p -> p.type().getSimpleName()).sorted().toList());
  }
}
