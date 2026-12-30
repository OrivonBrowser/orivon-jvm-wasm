import java.util.*;

/** Java that starts four more, none of them told how large its heap may be: each has to find room. */
public class FourAtOnce {
  public static void main(String[] args) throws Exception {
    List<Process> all = new ArrayList<>();
    for (int i = 0; i < 4; i++) all.add(new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-cp", System.getProperty("java.class.path"), "Child").redirectErrorStream(true).start());
    for (Process p : all) { String s = new String(p.getInputStream().readAllBytes()).trim(); System.out.println(s + " [" + p.waitFor() + "]"); }
  }
}

class Child { public static void main(String[] args) { byte[][] a = new byte[20][]; int n = 0; for (int i = 0; i < 20; i++) n += (a[i] = new byte[1 << 20]).length; System.out.println("room for " + n); } }
