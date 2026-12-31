// timeout: 120
import java.util.concurrent.CountDownLatch;

/** A Java that ends with all the threads it could begin, and another that starts at once, as a server does that is started again: three times. */
public class StartAfterFull {
    static String run(String what) throws Exception {
        Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-Xmx512m", "-cp", System.getProperty("java.class.path"), "StartAfterFull", what).redirectErrorStream(true).start();
        String said = new String(p.getInputStream().readAllBytes());
        // What the first lines of a Java of ours may be is no part of the answer.
        String last = said.isBlank() ? "" : said.strip().lines().reduce((a, b) -> b).get();
        return last + ", exit " + p.waitFor();
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            for (int i = 0; i < 3; i++) System.out.println(run("fill") + "; " + run("again"));
        } else if (args[0].equals("again")) System.out.println("started");
        else {
            CountDownLatch never = new CountDownLatch(1);
            int begun = 0;
            try {
                for (; begun < 400; begun++) { Thread t = new Thread(() -> { try { never.await(); } catch (InterruptedException e) { } }); t.setDaemon(true); t.start(); }
            } catch (OutOfMemoryError e) { }
            System.out.println("full " + (begun > 150));
            Runtime.getRuntime().halt(3);
        }
    }
}
