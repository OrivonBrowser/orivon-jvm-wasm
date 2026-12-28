import java.io.*;
import java.nio.file.*;
import java.util.*;

public class Environment {
  static String run(ProcessBuilder b) throws Exception { Process p = b.redirectErrorStream(true).start(); String s = new String(p.getInputStream().readAllBytes()).trim(); return s + " [" + p.waitFor() + "]"; }
  public static void main(String[] args) throws Exception {
    ProcessBuilder b = new ProcessBuilder("/usr/bin/env"); b.environment().clear(); b.environment().put("B", "2"); b.environment().put("A", "x=y z"); b.environment().put("U", "\u00e9\u4e16");
    System.out.println(new TreeSet<>(Arrays.asList(run(b).split("\n"))));
    b = new ProcessBuilder("/bin/sh", "-c", "echo \"$0|$1|$#\"; pwd", "zero", "a b", ""); b.directory(new File("/")); System.out.println(run(b));
    System.out.println(b.command().size() + " " + b.directory() + " " + b.redirectErrorStream() + " " + b.redirectInput());
    try { new ProcessBuilder("true").directory(new File("/no/such/folder")).start(); } catch (IOException e) { System.out.println("no such folder"); }
    Path script = Path.of("s.sh").toAbsolutePath(); Files.writeString(script, "#!/bin/sh\necho script got $1\nexit 4\n"); script.toFile().setExecutable(true);
    System.out.println(run(new ProcessBuilder(script.toString(), "arg")));
    Files.writeString(Path.of("plain"), "no"); try { new ProcessBuilder("./plain").start(); } catch (IOException e) { System.out.println("not executable"); }
  }
}
