// jars: ecj-3.47.0.jar
// timeout: 240
import java.io.PrintWriter;
import java.net.*;
import java.nio.file.*;
import org.eclipse.jdt.internal.compiler.batch.Main;

public class Ecj {
  public static void main(String[] args) throws Exception {
    Files.writeString(Path.of("Hello.java"), "public class Hello { record R(int a) {} public static String say() { return \"compiled here \" + new R(1); } }\n");
    Files.writeString(Path.of("Broken.java"), "class Broken { int f() { return \"no\"; } }\n");
    PrintWriter out = new PrintWriter(System.out, true);
    System.out.println(new Main(out, out, false, null, null).compile(new String[] {"-17", "-d", "classes", "-nowarn", "Hello.java"}));
    try (var l = new URLClassLoader(new URL[] {Path.of("classes").toUri().toURL()})) { System.out.println(l.loadClass("Hello").getMethod("say").invoke(null)); }
    var said = new java.io.StringWriter(); var quiet = new PrintWriter(said, true);
    System.out.println(new Main(quiet, quiet, false, null, null).compile(new String[] {"-17", "-d", "none", "Broken.java"}));
    System.out.println(said.toString().contains("Type mismatch: cannot convert from String to int"));
  }
}
