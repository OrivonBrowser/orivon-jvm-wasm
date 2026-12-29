import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.CRC32;

/** One command each for what a tab may do to a program: every way to hang, to wait, to write and to end. */
public class Life {
    static volatile long sink;

    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "hello" -> System.out.println("hello");
            case "exit" -> { System.out.println("exiting"); System.exit(Integer.parseInt(args[1])); }
            case "halt" -> { hook("halt"); System.out.println("halting"); System.out.flush(); Runtime.getRuntime().halt(Integer.parseInt(args[1])); }
            // An exit asked for while other threads compute, wait for a socket and write a file.
            case "busyexit" -> {
                String how = args[1];
                for (int i = 0; i < 4; i++) daemon(() -> hot(0));
                daemon(() -> { try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) { s.accept(); } });
                daemon(() -> write(Path.of(args[2]), 64, false));
                Thread.sleep(500);
                System.out.println("ending"); System.out.flush();
                if (how.equals("halt")) Runtime.getRuntime().halt(9); else System.exit(9);
            }
            case "hung" -> hung(args[1]);
            case "hook" -> { hook(args[1]); System.out.println("hooked"); Thread.sleep(Long.MAX_VALUE); }
            // A hook that writes a file: whether the end of the program lets it.
            case "write" -> write(Path.of(args[1]), Integer.parseInt(args[2]), false);
            case "replace" -> write(Path.of(args[1]), Integer.parseInt(args[2]), true);
            case "check" -> check(Path.of(args[1]));
            // A server on every address, as `new ServerSocket(port)` makes one.
            case "serveall" -> { try (ServerSocket s = new ServerSocket(Integer.parseInt(args[1]))) { System.out.println("listening on " + s.getLocalSocketAddress()); s.setSoTimeout(6000); try { s.accept(); System.out.println("accepted"); } catch (IOException e) { System.out.println("accept: " + e); } } catch (IOException e) { System.out.println("refused: " + e); } }
            case "dial" -> { try (Socket s = new Socket(args[1], Integer.parseInt(args[2]))) { s.getOutputStream().write("hello\n".getBytes()); System.out.println("answered " + new BufferedReader(new InputStreamReader(s.getInputStream())).readLine()); } catch (IOException e) { System.out.println("refused: " + e); } }
            // Small files written, read, listed and removed without a pause: every error is told, and how long the slowest call was.
            case "files" -> { long end = System.nanoTime() + Integer.parseInt(args[1]) * 1_000_000_000L, slowest = 0; int n = 0, errors = 0; System.out.println("going");
                for (; System.nanoTime() < end; n++) { Path p = Path.of("/work" + n % 20); long t = System.nanoTime(); try { Files.writeString(p, "text " + n); if (!Files.readString(p).equals("text " + n)) System.out.println("wrong at " + n); try (var l = Files.list(Path.of("/"))) { l.count(); } if (n % 3 == 0) Files.delete(p); } catch (IOException e) { errors++; System.out.println(e); } slowest = Math.max(slowest, System.nanoTime() - t); }
                System.out.println("errors " + errors); System.out.println("~" + n + " rounds, slowest " + slowest / 1_000_000 + " ms"); }
            case "serve" -> serve(Integer.parseInt(args[1]));
            case "second" -> second(Arrays.copyOfRange(args, 1, args.length));
            case "lock" -> lock(Path.of(args[1]), Integer.parseInt(args[2]), args[3]);
            case "append" -> append(Path.of(args[1]), Integer.parseInt(args[2]), args[3]);
            case "sum" -> System.out.println("sum " + work(Integer.parseInt(args[1])));
            case "echo" -> { var in = new BufferedReader(new InputStreamReader(System.in)); for (String l; (l = in.readLine()) != null; ) System.out.println("echo " + l); System.out.println("end of input"); }
            case "dump" -> { for (var e : new TreeMap<>(Thread.getAllStackTraces().entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> e.getKey().getName(), e -> e.getValue().length))).entrySet()) System.out.println(e.getKey()); }
            case "locale" -> System.out.println(Locale.getDefault() + " " + TimeZone.getDefault().getID() + " " + Runtime.getRuntime().availableProcessors());
            default -> { System.err.println("no such command: " + args[0]); System.exit(64); }
        }
    }

    interface Action { void run() throws Exception; }
    static Thread daemon(Action action) {
        Thread t = new Thread(() -> { try { action.run(); } catch (Exception e) { System.out.println("thread: " + e); } });
        t.setDaemon(true); t.start(); return t;
    }

    static void hook(String name) {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("hook " + name); System.out.flush();
            try { Files.writeString(Path.of("/hook-" + name), "ran"); } catch (IOException e) { System.out.println("hook: " + e); }
        }));
    }

    /** No call, no allocation: nothing but the loop's own poll lets the VM in. */
    static void hot(long limit) { long x = 1; for (long i = 1; i != limit; i++) { x = x * 31 + i; if (x == 42) sink = x; } sink = x; }
    static void allocating() { while (true) { byte[] b = new byte[1000]; b[7] = 1; sink += b[7]; } }
    static void natives() { ByteBuffer big = ByteBuffer.allocateDirect(200 << 20); CRC32 c = new CRC32(); while (true) { big.clear(); c.update(big); sink += c.getValue(); } }

    static void hung(String how) throws Exception {
        System.out.println("hanging in " + how); System.out.flush();
        switch (how) {
            case "loop" -> hot(0);
            case "allocation" -> allocating();
            case "native" -> natives();
            case "threads" -> { for (int i = 0; i < 12; i++) { int k = i; Thread t = new Thread(() -> { switch (k % 3) { case 0 -> hot(0); case 1 -> allocating(); default -> natives(); } }); t.start(); } }
            case "monitor" -> { Object o = new Object(); Thread t = new Thread(() -> { synchronized (o) { hot(0); } }); t.start(); Thread.sleep(200); synchronized (o) { System.out.println("never"); } }
            case "deadlock" -> { Object a = new Object(), b = new Object(); CountDownLatch l = new CountDownLatch(2);
                Thread t = new Thread(() -> { synchronized (a) { l.countDown(); await(l); synchronized (b) { sink++; } } }); t.start();
                synchronized (b) { l.countDown(); await(l); synchronized (a) { sink++; } } }
            case "sleep" -> Thread.sleep(Long.MAX_VALUE);
            case "accept" -> { try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) { s.accept(); } }
            case "stdin" -> System.in.read();
            case "hook" -> { Runtime.getRuntime().addShutdownHook(new Thread(() -> hot(0))); System.out.println("exiting into an endless hook"); System.exit(3); }
            case "output" -> { while (true) System.out.println("a line that never ends, again and again, as long as somebody reads it"); }
            default -> throw new IllegalArgumentException(how);
        }
    }
    static void await(CountDownLatch l) { try { l.await(); } catch (InterruptedException e) { throw new RuntimeException(e); } }

    /** Blocks of 1 MB, each full of its own number; `aside` writes beside the file and renames, as careful programs do. */
    static void write(Path file, int megabytes, boolean aside) throws Exception {
        Path to = aside ? file.resolveSibling(file.getFileName() + ".new") : file;
        try (FileChannel out = FileChannel.open(to, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            ByteBuffer block = ByteBuffer.allocate(1 << 20);
            for (int i = 0; i < megabytes; i++) {
                block.clear(); while (block.hasRemaining()) block.putInt(i ^ megabytes); block.flip();
                while (block.hasRemaining()) out.write(block);
                if (i % 16 == 15) { System.out.println("written " + (i + 1)); System.out.flush(); }
            }
            if (aside) out.force(true);
        }
        if (aside) Files.move(to, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        System.out.println("whole " + megabytes);
    }

    /** What stands in a file `write` wrote: how many blocks are right, and of which size it was to be. */
    static void check(Path file) throws Exception {
        if (!Files.exists(file)) { System.out.println("no file"); return; }
        long size = Files.size(file); int first = -1, right = 0, wrong = 0;
        try (FileChannel in = FileChannel.open(file)) {
            ByteBuffer block = ByteBuffer.allocate(1 << 20);
            for (int i = 0; ; i++) {
                block.clear(); while (block.hasRemaining() && in.read(block) > 0) { }
                block.flip(); if (block.remaining() == 0) break;
                if (first < 0) first = block.getInt(0);
                boolean ok = true; while (block.remaining() >= 4) if (block.getInt() != (i ^ first)) { ok = false; break; }
                if (ok) right++; else wrong++;
            }
        }
        System.out.println("of " + first + ": " + size + " bytes, blocks right " + right + ", wrong " + wrong);
    }

    static void serve(int port) throws Exception {
        try (ServerSocket s = new ServerSocket()) {
            s.bind(new InetSocketAddress("127.0.0.1", port), 50);
            System.out.println("listening on " + port);
            for (int n = 0; ; n++) { Socket c; try { c = s.accept(); } catch (IOException e) { System.out.println("accept: " + e); Thread.sleep(200); if (n > 5) return; continue; }
                Thread t = new Thread(() -> { try (c) { var in = new BufferedReader(new InputStreamReader(c.getInputStream())); var out = new PrintWriter(c.getOutputStream(), true); for (String l; (l = in.readLine()) != null; ) { if (l.equals("quit")) System.exit(0); out.println("pong " + l); } System.out.println("client gone"); } catch (IOException e) { System.out.println("client: " + e); } }); t.start(); }
        }
    }

    static void second(String[] args) throws Exception {
        List<String> line = new ArrayList<>(List.of(System.getProperty("java.home") + "/bin/java", "-Xmx64m", "-cp", System.getProperty("java.class.path"), "Life"));
        line.addAll(List.of(args));
        Process p = new ProcessBuilder(line).redirectErrorStream(true).start();
        System.out.println("second started");
        try (var in = p.inputReader()) { for (String l; (l = in.readLine()) != null; ) System.out.println("second: " + l); }
        System.out.println("second ended with " + p.waitFor());
    }

    /** A number in a file raised `times` times, each under an exclusive lock: with working locks the last is the sum of all. */
    static void lock(Path file, int times, String who) throws Exception {
        int longest = 0;
        for (int i = 0; i < times; i++) {
            long began = System.nanoTime();
            try (FileChannel f = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE); FileLock l = f.lock()) {
                longest = Math.max(longest, (int) ((System.nanoTime() - began) / 1_000_000));
                ByteBuffer b = ByteBuffer.allocate(8); f.read(b, 0);
                long was = b.position() == 8 ? b.getLong(0) : 0;
                if (i % 7 == 0) Thread.sleep(1);
                b.clear(); b.putLong(0, was + 1); f.write(b, 0);
                if (i == times - 1) System.out.println(who + " last " + (was + 1));
            }
        }
        System.out.println(who + " done, longest wait ms " + longest);
    }

    /** Lines added to one file without a lock: O_APPEND keeps each whole. */
    static void append(Path file, int times, String who) throws Exception {
        try (var out = new FileOutputStream(file.toFile(), true)) { for (int i = 0; i < times; i++) out.write((who + ":" + i + ":" + "x".repeat(50) + "\n").getBytes()); }
        System.out.println(who + " appended");
    }

    static long work(int rounds) {
        long sum = 0;
        for (int r = 0; r < rounds; r++) { Map<String, Integer> m = new HashMap<>(); for (int i = 0; i < 20_000; i++) m.merge("w" + (i * 7919 % 1009), i, Integer::sum); for (var e : m.entrySet()) sum += e.getKey().hashCode() ^ e.getValue(); }
        return sum;
    }
}
