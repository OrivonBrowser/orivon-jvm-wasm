// timeout: 120
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class Programs {
  static String run(String... c) throws Exception { Process p = new ProcessBuilder(c).redirectErrorStream(true).start(); String s = new String(p.getInputStream().readAllBytes()); return s.trim() + " [" + p.waitFor() + "]"; }
  public static void main(String[] args) throws Exception {
    System.out.println(run("/bin/echo", "a b", "$HOME", "*", "\"q\""));
    System.out.println(run("/bin/sh", "-c", "echo out; echo err >&2; exit 5"));
    System.out.println(run("sh", "-c", "kill -TERM $$"));
    try { new ProcessBuilder("/no/such/program").start(); } catch (IOException e) { System.out.println("cannot run " + e.getMessage().contains("/no/such/program")); }
    List<Process> line = ProcessBuilder.startPipeline(List.of(new ProcessBuilder("/bin/sh", "-c", "printf 'b\\na\\nb\\n'"), new ProcessBuilder("sort"), new ProcessBuilder("uniq", "-c")));
    System.out.println(new String(line.get(2).getInputStream().readAllBytes()).replaceAll(" +", " ").trim());
    Process p = Runtime.getRuntime().exec(new String[] {"cat"}); var w = new PrintWriter(p.getOutputStream(), true); var r = new BufferedReader(new InputStreamReader(p.getInputStream()));
    for (int i = 0; i < 100; i++) { w.println("line " + i); if (!r.readLine().equals("line " + i)) throw new AssertionError(); } w.close(); System.out.println("100 round trips " + p.waitFor());
    for (int i = 0; i < 20; i++) if (new ProcessBuilder("true").start().waitFor() != 0) throw new AssertionError(); System.out.println("20 started");
  }
}
