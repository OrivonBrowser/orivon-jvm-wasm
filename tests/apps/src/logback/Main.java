import org.slf4j.*;
public class Main {
    public static void main(String[] a) throws Exception {
        var log = LoggerFactory.getLogger("app.x");
        var ts = new Thread[4];
        for (int t = 0; t < 4; t++) { final int n = t; ts[t] = new Thread(() -> { MDC.put("k", "v" + n); for (int i = 0; i < 5000; i++) log.info("m {} {}", n, i); }, "w" + n); ts[t].start(); }
        for (var t : ts) t.join();
        log.trace("no"); log.error("boom", new IllegalStateException("x"));
        LoggerFactory.getLogger("console").warn("to console {}", 42);
        ((ch.qos.logback.classic.LoggerContext) LoggerFactory.getILoggerFactory()).stop();
        var lines = java.nio.file.Files.readAllLines(java.nio.file.Path.of("a.log"));
        System.out.println(lines.stream().filter(l -> l.startsWith("INFO ")).count() + " " + lines.stream().filter(l -> l.startsWith("ERROR")).count() + " " + lines.stream().anyMatch(l -> l.equals("INFO  app.x [w2] v2 m 2 4999")));
    }
}
