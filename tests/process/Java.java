// timeout: 180
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class Java {
  static ProcessBuilder java(String... args) {
    List<String> c = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-XX:-UsePerfData", "-Xmx64m", "-cp", System.getProperty("java.class.path"), "Java"));
    c.addAll(List.of(args)); ProcessBuilder b = new ProcessBuilder(c); b.environment().remove("JAVA_TOOL_OPTIONS"); return b;
  }
  public static void main(String[] args) throws Exception {
    if (args.length > 0) { child(args); return; }
    Process p = java("cat").start(); try (var o = p.getOutputStream()) { o.write("through the pipe\n".getBytes()); }
    System.out.print(new String(p.getInputStream().readAllBytes())); System.out.println(p.waitFor() + " " + new String(p.getErrorStream().readAllBytes()).trim());
    p = java("exit", "3").start(); System.out.println(p.waitFor() + " " + p.exitValue() + " " + p.isAlive());
    ProcessBuilder b = java("env", "V"); b.environment().put("V", "value with spaces"); b.directory(Files.createDirectories(Path.of("sub")).toFile()); b.redirectErrorStream(true);
    System.out.print(new String(b.start().getInputStream().readAllBytes()));
    Files.writeString(Path.of("in"), "from a file\n"); b = java("cat").redirectInput(new File("in")).redirectOutput(new File("out")).redirectError(ProcessBuilder.Redirect.DISCARD); System.out.println(b.start().waitFor()); System.out.print(Files.readString(Path.of("out")));
    java("cat").redirectInput(new File("in")).redirectOutput(ProcessBuilder.Redirect.appendTo(new File("out"))).start().waitFor(); System.out.println(Files.readAllLines(Path.of("out")).size());
    System.out.flush(); System.out.println(java("say", "inherited").inheritIO().start().waitFor());
    p = java("sleep").start(); System.out.println(p.getInputStream().read() == (int) 114); System.out.println(p.waitFor(100, TimeUnit.MILLISECONDS) + " " + p.isAlive() + " " + (p.pid() > 0 && p.pid() != ProcessHandle.current().pid()));
    p.destroy(); System.out.println(p.waitFor(30, TimeUnit.SECONDS) + " " + p.exitValue());
    p = java("sleep").start(); p.getInputStream().read(); System.out.println(p.destroyForcibly().waitFor());
  }
  static void child(String[] a) throws Exception {
    switch (a[0]) {
      case "cat" -> System.in.transferTo(System.out);
      case "exit" -> System.exit(Integer.parseInt(a[1]));
      case "env" -> System.out.println(System.getenv(a[1]) + " | " + Path.of("").toAbsolutePath().getFileName());
      case "say" -> System.out.println(a[1]);
      case "sleep" -> { System.out.print("r"); System.out.flush(); Thread.sleep(120000); }
    }
    System.out.flush();
  }
}
