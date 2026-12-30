import java.io.*;
import java.net.*;
import java.util.*;

/** Round trips to an echo server, one after the other, from `threads` connections: each slower than 500 ms is told, with what else the program did meanwhile. port, seconds, pause ms, threads */
public class Ping {
    static volatile long beat;
    public static void main(String[] a) throws Exception {
        int port = Integer.parseInt(a[0]), seconds = Integer.parseInt(a[1]), pause = Integer.parseInt(a[2]), threads = Integer.parseInt(a[3]);
        long end = System.nanoTime() + seconds * 1_000_000_000L, began = System.nanoTime(); long[] longest = new long[1], beats = new long[1];
        Life.daemon(() -> { long last = System.nanoTime(); while (true) { Thread.sleep(20); long now = System.nanoTime(); beats[0] = Math.max(beats[0], now - last); last = now; } });
        List<Thread> all = new ArrayList<>(); List<Long> took = Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < threads; i++) { int me = i; all.add(Life.daemon(() -> { try (Socket s = new Socket("127.0.0.1", port)) { s.setTcpNoDelay(true); var in = new BufferedReader(new InputStreamReader(s.getInputStream())); var out = s.getOutputStream(); for (int n = 0; System.nanoTime() < end; n++) { long t = System.nanoTime(); out.write(("ping " + n + "\n").getBytes()); long w = System.nanoTime(); String got = in.readLine(); long now = System.nanoTime(); if (!("ping " + n).equals(got)) System.out.println("wrong: " + got); took.add((now - t) / 1000); if (now - t > 500_000_000L) System.out.println("~at " + (t - began) / 1_000_000 + " ms, connection " + me + ", trip " + n + ": write " + (w - t) / 1_000_000 + " ms, answer after " + (now - w) / 1_000_000 + " ms"); if (pause > 0) Thread.sleep(pause); } } })); }
        for (Thread t : all) t.join();
        Collections.sort(took); int n = took.size();
        System.out.println("~" + n + " trips, p50 " + took.get(n / 2) + " us, p99 " + took.get(n * 99 / 100) + ", max " + took.get(n - 1) + "; a thread that sleeps 20 ms was away for " + beats[0] / 1_000_000 + " ms at most");
        System.out.println("over");
    }
}
