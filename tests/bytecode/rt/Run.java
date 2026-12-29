package rt;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/**
 * Runs cases: Run <cases.zip> <list file> [key=value]...
 *   modes=bcl     body, caller, loop       reps=4      runs of each in one class loader
 *   calls=0       at least so many calls of each body, however few its vectors
 *   loaders=1     as often from new        n=4         rounds of the loop, 6 at most where the case has loops of its own
 *   threads=1     at once, on the same classes where a case changes nothing       gc=0   1: a thread that collects, and looks at every thread's stack, all the time
 *   text=0        1: the answers in words
 * For each case and mode a line "=<name> <mode> <first> <second>[ <run>:<other>]...": the numbers of what the first run and
 * the second gave, and every later run that gave something else than the second.
 */
public class Run {
  static final Map<String, byte[]> classes = new HashMap<>();
  static final class Loader extends ClassLoader {
    static { registerAsParallelCapable(); }
    Loader() { super("gen", Run.class.getClassLoader()); }
    @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
      if (!name.equals("rt.S") && !name.startsWith("b.")) return super.loadClass(name, resolve);
      synchronized (getClassLoadingLock(name)) {
        Class<?> c = findLoadedClass(name);
        if (c != null) return c;
        byte[] b = classes.get(name);
        if (b == null) throw new ClassNotFoundException(name);
        return defineClass(name, b, 0, b.length);
      }
    }
  }

  static int least = 4, reps, calls = 0, n = 4, threads = 1, loaders = 1;
  static boolean text;
  static final PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), false, StandardCharsets.UTF_8);
  static void say(String s) { synchronized (out) { out.print("\n" + s + "\n"); out.flush(); } }

  static String one(Case[] cases, int mode, int from) {
    StringBuilder line = new StringBuilder();
    long first = 0, second = 0;
    for (int r = 0; r < reps; r++) {
      Sink s = new Sink(text && r < 2);
      cases[r % cases.length].run(s, mode, n);
      if (r == 0) first = s.hash; else if (r == 1) second = s.hash;
      else if (s.hash != second && line.length() < 100) line.append(' ').append(r).append(':').append(Long.toHexString(s.hash));
      if (s.text != null) line.append("\n run ").append(r).append('\n').append(s.text);
    }
    return Long.toHexString(first) + " " + Long.toHexString(second) + line;
  }
  static Case make(ClassLoader l, String name) throws Exception {
    return (Case) Class.forName("b." + name, true, l).getDeclaredConstructor().newInstance();
  }
  static String run(String name, int mode, boolean pure) throws Exception {
    if (threads == 1) return one(new Case[] {make(new Loader(), name)}, mode, 0);
    ClassLoader shared = new Loader();
    CyclicBarrier start = new CyclicBarrier(threads);
    List<Future<String>> all = new ArrayList<>();
    for (int t = 0; t < threads; t++) {
      all.add(pool.submit(() -> {
        Case c = make(pure ? shared : new Loader(), name);
        start.await();
        return one(new Case[] {c}, mode, 0);
      }));
    }
    String a = null;
    for (var f : all) {
      String b = f.get();
      if (a == null) a = b; else if (!a.equals(b)) return a + " BUT " + b;
    }
    return a;
  }
  static ExecutorService pool;

  public static void main(String[] args) throws Exception {
    String modes = "bcl"; boolean gc = false;
    for (int i = 2; i < args.length; i++) {
      String[] kv = args[i].split("=", 2);
      switch (kv[0]) {
        case "modes" -> modes = kv[1]; case "calls" -> calls = Integer.parseInt(kv[1]); case "reps" -> least = Integer.parseInt(kv[1]); case "n" -> n = Integer.parseInt(kv[1]);
        case "threads" -> threads = Integer.parseInt(kv[1]); case "loaders" -> loaders = Integer.parseInt(kv[1]);
        case "gc" -> gc = kv[1].equals("1"); case "text" -> text = kv[1].equals("1");
        default -> throw new IllegalArgumentException(args[i]);
      }
    }
    // Lines "<name> <flags> <vectors>"; b.<name>, and with it b.<name>$..., and b.K... that all share.
    List<String> lines = Files.readAllLines(Path.of(args[1]));
    Set<String> wanted = new HashSet<>();
    for (String l : lines) wanted.add(l.split(" ")[0]);
    try (ZipFile z = new ZipFile(args[0])) {
      for (var e : Collections.list(z.entries())) {
        String c = e.getName().replace(".class", "").replace('/', '.');
        String base = c.startsWith("b.") ? c.substring(2).split("\\$")[0] : "";
        if (c.equals("rt.S") || base.startsWith("K") || wanted.contains(base)) classes.put(c, z.getInputStream(e).readAllBytes());
      }
    }
    if (threads > 1) pool = Executors.newFixedThreadPool(threads, r -> { Thread t = new Thread(null, r, "main", 1 << 20); t.setDaemon(true); return t; });
    if (gc) {
      Thread t = new Thread(() -> { while (true) { System.gc(); Thread.getAllStackTraces(); try { Thread.sleep(1); } catch (InterruptedException e) { return; } } }, "collector");
      t.setDaemon(true); t.start();
    }
    int rounds = n;
    for (String l : lines) {
      String[] w = l.split(" ");
      boolean pure = w[1].contains("p");
      n = w[1].contains("h") ? Math.min(rounds, 6) : rounds;
      for (int m = 0; m < 3; m++) {
        char c = "bcl".charAt(m);
        if (modes.indexOf(c) < 0 || w[1].indexOf(Character.toUpperCase(c)) >= 0) continue;  // a capital: not in this mode
        // In a loop its rounds are the calls.
        reps = Math.max(least, calls / Math.max(1, Integer.parseInt(w[2])) / (m == 2 ? n : 1) + 1);
        for (int k = 0; k < loaders; k++) {
          String answer;
          try { answer = run(w[0], m, pure); } catch (Throwable t) { Throwable u = t instanceof ExecutionException ? t.getCause() : t; answer = "FAILED " + Sink.trace(u).replace('\n', ' '); }
          say("=" + w[0] + " " + c + (k == 0 ? "" : "" + k) + " " + answer);
        }
      }
    }
    say("=end");
    System.exit(0);
  }
}
