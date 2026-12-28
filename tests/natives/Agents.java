// timeout: 120
import java.io.*;
import java.lang.instrument.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

public class Agents {
  static class Agent { }
  public static void premain(String a, Instrumentation i) { System.out.println("premain " + a + " " + (i.getObjectSize(new long[10]) > 80) + " " + (i.getAllLoadedClasses().length > 100)); i.addTransformer(new ClassFileTransformer() { public byte[] transform(ClassLoader l, String n, Class<?> c, java.security.ProtectionDomain p, byte[] b) { if ("Agents$Agent".equals(n)) System.out.println("transform " + n); return null; } }); }
  static String java(String... more) throws Exception { List<String> c = new ArrayList<>(List.of(System.getProperty("java.home") + "/bin/java", "-XX:-UsePerfData")); c.addAll(List.of(more)); Process p = new ProcessBuilder(c).redirectErrorStream(false).start(); return new String(p.getInputStream().readAllBytes()).trim() + " [" + p.waitFor() + "]"; }
  public static void main(String[] args) throws Exception {
    String cp = System.getProperty("java.class.path");
    if (args.length > 0) { System.out.println("main " + new Agent().getClass().getName()); return; }
    Manifest m = new Manifest(); m.getMainAttributes().putValue("Manifest-Version", "1.0"); m.getMainAttributes().putValue("Premain-Class", "Agents");
    try (JarOutputStream j = new JarOutputStream(new FileOutputStream("agent.jar"), m)) { }
    System.out.println(java("-javaagent:agent.jar=hello", "-cp", cp, "Agents", "x"));
    // The debugger's agent listens, and answers the handshake.
    int port; try (ServerSocket s = new ServerSocket(0)) { port = s.getLocalPort(); }
    Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-XX:-UsePerfData", "-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=127.0.0.1:" + port, "-cp", cp, "Agents", "x").start();
    new BufferedReader(new InputStreamReader(p.getInputStream())).readLine(); try (Socket s = new Socket("127.0.0.1", port)) { s.getOutputStream().write("JDWP-Handshake".getBytes()); System.out.println(new String(s.getInputStream().readNBytes(14))); }
    p.destroy(); p.waitFor();
  }
}
