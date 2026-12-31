import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public class Main {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), false, "UTF-8");
        String cmd = args.length == 0 ? "" : args[0];
        switch (cmd) {
            case "args" -> { for (int i = 1; i < args.length; i++) out.println("[" + args[i] + "]"); }
            case "env" -> { for (int i = 1; i < args.length; i++) out.println(args[i] + "=" + System.getenv(args[i])); }
            case "prop" -> { for (int i = 1; i < args.length; i++) out.println(args[i] + "=" + System.getProperty(args[i])); }
            case "cwd" -> { out.println(System.getProperty("user.dir")); out.println(new File("marker.txt").exists()); }
            case "mem" -> out.println(Runtime.getRuntime().maxMemory() / 1048576);
            case "cat" -> { byte[] b = new byte[4096]; int n; long total = 0; while ((n = System.in.read(b)) > 0) { total += n; out.write(b, 0, n); out.flush(); } System.err.println("read " + total); }
            case "count" -> { byte[] b = new byte[65536]; int n; long total = 0, sum = 0; while ((n = System.in.read(b)) > 0) { total += n; for (int i = 0; i < n; i++) sum += b[i]; } out.println("read " + total + " sum " + sum); }
            case "lines" -> { BufferedReader in = new BufferedReader(new InputStreamReader(System.in, "UTF-8")); out.println("ready"); out.flush(); for (String l; (l = in.readLine()) != null; ) { out.println("got " + l); out.flush(); if (l.equals("stop")) break; } out.println("end of input"); }
            case "flood" -> { int mb = Integer.parseInt(args[1]); byte[] b = new byte[65536]; for (int i = 0; i < b.length; i++) b[i] = (byte) ('a' + i % 26); for (int i = 0; i < mb * 16; i++) out.write(b); out.flush(); System.err.println("done"); }
            case "both" -> { for (int i = 0; i < 2000; i++) { out.println("o" + i); out.flush(); System.err.println("e" + i); } }
            case "exit" -> System.exit(Integer.parseInt(args[1]));
            case "halt" -> { out.println("halting"); out.flush(); Runtime.getRuntime().halt(Integer.parseInt(args[1])); }
            case "throw" -> throw new RuntimeException("boom");
            case "error" -> throw new AssertionError("bad");
            case "sleep" -> { Runtime.getRuntime().addShutdownHook(new Thread(() -> { System.out.println("hook ran"); System.out.flush(); })); out.println("sleeping"); out.flush(); Thread.sleep(Long.parseLong(args[1])); out.println("woke"); }
            case "enc" -> { System.out.println("héllo ☃ 日本"); System.out.println(java.nio.charset.Charset.defaultCharset()); }
            case "write" -> { Files.writeString(Path.of(args[1]), "written by java\n"); out.println(Files.readString(Path.of(args[1])).trim()); }
            case "start" -> { Process p = new ProcessBuilder(java.util.Arrays.copyOfRange(args, 1, args.length)).redirectErrorStream(true).start(); p.getInputStream().transferTo(out); out.println("ended " + p.waitFor()); }
            case "read" -> out.println(Files.readString(Path.of(args[1])).trim());
            case "cls" -> { out.println(Class.forName("lib.Util").getDeclaredMethod("hello").invoke(null)); }
            default -> out.println("usage");
        }
        out.flush();
    }
}
