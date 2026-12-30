// The end a library can bring: FatalError.
// native: libfatal.so fatal.c
// release: 21
public class JniFatal {
    static native void fatal(String why);
    public static void main(String[] args) throws Exception {
        String home = System.getProperty("java.home"), lib = System.getProperty("java.library.path"), cp = System.getProperty("java.class.path");
        if (args.length == 0) {
            for (String which : new String[] {"fatal"}) {
                Process p = new ProcessBuilder(home + "/bin/java", "-XX:-UsePerfData", "-XX:-CreateCoredumpOnCrash", "-Djava.library.path=" + lib, "--enable-native-access=ALL-UNNAMED", "-cp", cp, "JniFatal", which).start();
                String out = new String(p.getInputStream().readAllBytes()), err = new String(p.getErrorStream().readAllBytes());
                int st = p.waitFor();
                System.out.println(out.lines().filter(l -> !l.startsWith("#") && !l.isEmpty()).reduce("", (a, b) -> a + "|" + b));
                System.out.println(which + " ended " + (st == 0 ? "well" : "badly") + " said " + (out + err).contains("FATAL ERROR in native method: the reason"));
            }
            return;
        }
        System.loadLibrary("fatal");
        System.out.println("before"); System.out.flush(); fatal("the reason"); System.out.println("went on");
    }
}
