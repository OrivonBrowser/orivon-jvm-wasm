// timeout: 180
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class Output {
  public static void main(String[] args) throws Exception {
    Process p = new ProcessBuilder("/bin/sh", "-c", "head -c 3000000 /dev/zero; head -c 2000000 /dev/zero >&2").start();
    var err = CompletableFuture.supplyAsync(() -> { try { return p.getErrorStream().readAllBytes().length; } catch (IOException e) { return -1; } });
    System.out.println(p.getInputStream().readAllBytes().length + " " + err.get(60, TimeUnit.SECONDS) + " " + p.waitFor());
    Process w = new ProcessBuilder("wc", "-c").start(); try (var o = w.getOutputStream()) { o.write(new byte[4000000]); }
    System.out.println(new String(w.getInputStream().readAllBytes()).trim() + " " + w.waitFor());
    Process gone = new ProcessBuilder("true").start(); gone.waitFor();
    try { var o = gone.getOutputStream(); o.write(new byte[1 << 20]); o.flush(); System.out.println("written to nobody"); } catch (IOException e) { System.out.println("broken pipe"); }
    ExecutorService es = Executors.newFixedThreadPool(4); List<Future<String>> fs = new ArrayList<>();
    for (int i = 0; i < 16; i++) { int v = i; fs.add(es.submit(() -> new String(new ProcessBuilder("echo", "n" + v).start().getInputStream().readAllBytes()).trim())); }
    for (var f : fs) System.out.print(f.get() + " "); System.out.println(); es.shutdown();
  }
}
