import com.sun.net.httpserver.*;
import java.lang.invoke.*;
import java.lang.management.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** A server and its clients in one program for hours: JSON over HTTP, a map that changes, files, threads and class loaders made and dropped. One line a minute. */
public class Soak {
    static final ConcurrentHashMap<Integer, Map<String, Object>> store = new ConcurrentHashMap<>();
    static final AtomicLong asked = new AtomicLong(), wrong = new AtomicLong(), errors = new AtomicLong(), threads = new AtomicLong(), loaders = new AtomicLong(), files = new AtomicLong();
    static volatile String lastError = "";

    /** minutes, port, loaders a second, threads a second, clients */
    public static void main(String[] a) throws Exception {
        int minutes = Integer.parseInt(a[0]), port = Integer.parseInt(a[1]), loadersEach = Integer.parseInt(a[2]), threadsEach = Integer.parseInt(a[3]), clients = Integer.parseInt(a[4]);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 50);
        server.setExecutor(Executors.newFixedThreadPool(4, r -> { Thread t = new Thread(r); t.setDaemon(true); return t; }));
        server.createContext("/item", x -> { try (x) {
            int id = Integer.parseInt(x.getRequestURI().getPath().substring(6)); byte[] out;
            if (x.getRequestMethod().equals("PUT")) { Object v = new Json(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).value(); @SuppressWarnings("unchecked") var m = (Map<String, Object>) v; store.put(id, m); if (store.size() > 5000) store.keySet().removeIf(k -> k % 2 == id % 2); out = "{\"ok\":true}".getBytes(); }
            else { var m = store.get(id); out = (m == null ? "null" : Json.text(m)).getBytes(StandardCharsets.UTF_8); }
            x.getResponseHeaders().set("Content-Type", "application/json"); x.sendResponseHeaders(200, out.length); x.getResponseBody().write(out);
        } });
        server.start(); System.out.println("serving");
        long end = System.nanoTime() + minutes * 60_000_000_000L;
        for (int c = 0; c < clients; c++) { int me = c; run(end, () -> client(port, me, end)); }
        run(end, () -> { Path dir = Files.createDirectories(Path.of("/soak")); Random r = new Random(3); while (System.nanoTime() < end) { Path p = dir.resolve("f" + r.nextInt(200)); byte[] b = new byte[r.nextInt(100_000)]; r.nextBytes(b); Files.write(p, b); if (!Arrays.equals(Files.readAllBytes(p), b)) wrong.incrementAndGet(); if (r.nextInt(3) == 0) Files.delete(p); files.incrementAndGet(); Thread.sleep(50); } });
        run(end, () -> { while (threadsEach > 0 && System.nanoTime() < end) { Thread t = new Thread(threads::incrementAndGet); t.start(); t.join(); Thread.sleep(1000 / threadsEach); } });
        run(end, () -> { for (int i = 0; loadersEach > 0 && System.nanoTime() < end; i++) { try { if ((int) Limits.all(new Limits.Own().of("L", Limits.classOf("L", 5, i))).invokeExact(3, 300) != Limits.expected(5, i, 3, 300)) wrong.incrementAndGet(); } catch (Throwable e) { throw new Exception(e); } loaders.incrementAndGet(); Thread.sleep(1000 / loadersEach); } });
        var memory = ManagementFactory.getMemoryMXBean(); long lastAsked = 0;
        for (int m = 1; m <= minutes; m++) {
            Thread.sleep(60_000); long n = asked.get(); long t = System.nanoTime(); Life.work(10); long took = (System.nanoTime() - t) / 1_000_000;
            System.out.println("minute " + m + " | asked " + (n - lastAsked) + " | wrong " + wrong + " | errors " + errors + " " + lastError + " | threads " + threads + " | loaders " + loaders + " unloaded " + ManagementFactory.getClassLoadingMXBean().getUnloadedClassCount() + " | files " + files + " | heap " + (memory.getHeapMemoryUsage().getUsed() >> 20) + "/" + (memory.getHeapMemoryUsage().getCommitted() >> 20) + " | other " + (memory.getNonHeapMemoryUsage().getUsed() >> 20) + " | known work " + took + " ms | live threads " + Thread.activeCount());
            lastAsked = n;
        }
        server.stop(0); System.out.println("over, wrong " + wrong + ", errors " + errors); System.exit(0);
    }
    static void run(long end, Life.Action a) { Life.daemon(() -> { while (System.nanoTime() < end) try { a.run(); } catch (Exception e) { errors.incrementAndGet(); lastError = e.toString(); Thread.sleep(200); } }); }

    static void client(int port, int me, long end) throws Exception {
        try (HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            Random r = new Random(me); Map<Integer, String> mine = new HashMap<>();
            while (System.nanoTime() < end) {
                int id = r.nextInt(1000) * 10 + me; URI at = URI.create("http://127.0.0.1:" + port + "/item/" + id);
                Map<String, Object> v = new LinkedHashMap<>(); v.put("id", (double) id); v.put("name", "n\u00e9 \"" + r.nextInt() + "\"\n"); v.put("list", List.of(1.0, true, "x".repeat(r.nextInt(300)))); String text = Json.text(v);
                http.send(HttpRequest.newBuilder(at).PUT(HttpRequest.BodyPublishers.ofString(text)).build(), HttpResponse.BodyHandlers.ofString());
                String got = http.send(HttpRequest.newBuilder(at).build(), HttpResponse.BodyHandlers.ofString()).body();
                if (!got.equals(text) && !got.equals("null")) wrong.incrementAndGet();
                asked.addAndGet(2); Thread.sleep(10);
            }
        }
    }

    /** As much of JSON as this needs. */
    static final class Json {
        final String s; int i; Json(String s) { this.s = s; }
        Object value() {
            char c = s.charAt(i);
            if (c == '{') { Map<String, Object> m = new LinkedHashMap<>(); i++; while (s.charAt(i) != '}') { if (s.charAt(i) == ',') i++; String k = (String) value(); i++; m.put(k, value()); } i++; return m; }
            if (c == '[') { List<Object> l = new ArrayList<>(); i++; while (s.charAt(i) != ']') { if (s.charAt(i) == ',') i++; l.add(value()); } i++; return l; }
            if (c == '"') { StringBuilder b = new StringBuilder(); i++; while ((c = s.charAt(i++)) != '"') { if (c == '\\') { c = s.charAt(i++); if (c == 'n') c = '\n'; } b.append(c); } return b.toString(); }
            if (s.startsWith("true", i)) { i += 4; return true; }
            int from = i; while (i < s.length() && "+-.eE0123456789".indexOf(s.charAt(i)) >= 0) i++; return Double.parseDouble(s.substring(from, i));
        }
        static String text(Object o) {
            if (o instanceof Map<?, ?> m) { StringJoiner j = new StringJoiner(",", "{", "}"); m.forEach((k, v) -> j.add(text(k) + ":" + text(v))); return j.toString(); }
            if (o instanceof List<?> l) { StringJoiner j = new StringJoiner(",", "[", "]"); l.forEach(v -> j.add(text(v))); return j.toString(); }
            if (o instanceof String t) return '"' + t.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + '"';
            return String.valueOf(o);
        }
    }
}
