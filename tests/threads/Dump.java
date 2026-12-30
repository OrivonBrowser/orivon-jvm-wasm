// A dump of all threads (SIGQUIT) shows a thread's whole stack, not only its top.
public class Dump {
    static void outer() throws Exception { middle(); }
    static void middle() throws Exception { inner(); }
    static void inner() throws Exception { synchronized (Dump.class) { Thread.sleep(600_000); } }
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            Process p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-cp", System.getProperty("java.class.path"), "Dump", "wait").redirectErrorStream(true).start();
            try (var in = p.inputReader()) {
                StringBuilder found = new StringBuilder();
                for (String line; (line = in.readLine()) != null && !line.contains("Dump.main"); ) {
                    if (line.equals("ready")) new ProcessBuilder("kill", "-3", Long.toString(p.pid())).start().waitFor();
                    if (line.contains("at Dump.") || line.contains("- locked")) found.append(line.trim().replaceAll("0x[0-9a-f]+", "ADDRESS")).append('\n');
                }
                System.out.print(found);
            }
            p.destroyForcibly().waitFor();
            return;
        }
        Thread watch = new Thread(() -> { try { Thread.sleep(1000); } catch (InterruptedException e) {} System.out.println("ready"); });
        watch.start();
        outer();
    }
}
