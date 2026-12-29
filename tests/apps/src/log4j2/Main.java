import org.apache.logging.log4j.*;
public class Main {
    public static void main(String[] a) throws Exception {
        var log = LogManager.getLogger("app.x");
        var ts = new Thread[4];
        for (int t = 0; t < 4; t++) { final int n = t; ts[t] = new Thread(() -> { ThreadContext.put("k", "v" + n); for (int i = 0; i < 5000; i++) log.info("m {} {}", n, i); }, "w" + n); ts[t].start(); }
        for (var t : ts) t.join();
        log.error("boom", new IllegalStateException("x"));
        LogManager.getLogger("console").warn("to console {}", 42);
        ((org.apache.logging.log4j.core.LoggerContext) LogManager.getContext(false)).stop(60, java.util.concurrent.TimeUnit.SECONDS);
        var lines = java.nio.file.Files.readAllLines(java.nio.file.Path.of("a.log"));
        System.out.println(lines.stream().filter(l -> l.startsWith("INFO ")).count() + " " + lines.stream().filter(l -> l.startsWith("ERROR")).count() + " " + lines.stream().anyMatch(l -> l.equals("INFO  app.x [w2] v2 m 2 4999")));
        var roll = new java.io.File(".").list((d, f) -> f.startsWith("r-"));
        System.out.println(roll.length > 1);
    }
}
