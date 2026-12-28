// timeout: 180
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

// Runtime.exec of sh and the programs beside it, and what ProcessHandle says of them; no zombie, no lost end.
public class Shell {
  static String out(Process p) throws Exception { String s = new String(p.getInputStream().readAllBytes()).trim(); return s + " [" + p.waitFor() + "]"; }
  static String sh(String script) throws Exception { return out(Runtime.getRuntime().exec(new String[] {"sh", "-c", script})); }
  public static void main(String[] args) throws Exception {
    System.out.println(sh("for i in 1 2 3; do echo $i; done | sort -r | tr '\\n' ' '"));
    System.out.println(sh("echo x > s.txt; cat s.txt; ls s.txt; rm s.txt; test -e s.txt || echo gone"));
    System.out.println(sh("sleep 1 & sleep 1 & wait; echo both"));
    System.out.println(sh("echo $((6*7)); printf '%s|' a b; echo; basename /a/b/c; dirname /a/b/c"));
    System.out.println(out(Runtime.getRuntime().exec("ls /usr/lib/jvm/nothing-there")).endsWith("[0]"));
    System.out.println(out(new ProcessBuilder("sh").redirectInput(new File(Files.writeString(Path.of("s.sh"), "echo from stdin\n").toString())).start()));
    Files.writeString(Path.of("run.sh"), "#!/bin/sh\necho script $1\n"); new File("run.sh").setExecutable(true);
    System.out.println(out(new ProcessBuilder("./run.sh", "arg").start()));
    System.out.println(out(new ProcessBuilder("env", "-i", "A=b", "env").start()));
    // Many at once, then many in a row: every end arrives.
    var all = new ArrayList<CompletableFuture<Integer>>();
    for (int i = 0; i < 12; i++) all.add(new ProcessBuilder("sh", "-c", "exit " + i).start().onExit().thenApply(Process::exitValue));
    int sum = 0; for (var f : all) sum += f.get(30, TimeUnit.SECONDS); System.out.println("sum " + sum);
    for (int i = 0; i < 100; i++) if (new ProcessBuilder("true").start().waitFor() != 0) throw new AssertionError(); System.out.println("100 in a row");
    // The reaper has collected them all: none is still a child.
    Thread.sleep(500); System.out.println("children " + ProcessHandle.current().children().count() + " descendants " + ProcessHandle.current().descendants().count());
    Process p = new ProcessBuilder("sh", "-c", "sleep 30 & echo up; wait").start(); var r = new BufferedReader(new InputStreamReader(p.getInputStream())); System.out.println(r.readLine());
    System.out.println("child " + (ProcessHandle.current().children().count() == 1) + " grandchild " + (p.descendants().count() == 1));
    System.out.println("command " + p.info().command().map(c -> c.endsWith("sh") || c.endsWith("dash")).orElse(false) + " start " + p.info().startInstant().isPresent() + " cpu " + p.info().totalCpuDuration().isPresent());
    p.descendants().forEach(ProcessHandle::destroy); System.out.println(p.waitFor(20, TimeUnit.SECONDS));
    System.out.println(ProcessHandle.allProcesses().anyMatch(h -> h.pid() == ProcessHandle.current().pid()));
  }
}
