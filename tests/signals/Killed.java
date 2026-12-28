// timeout: 180
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class Killed {
  public static void main(String[] args) throws Exception {
    if (args.length > 0) {
      Runtime.getRuntime().addShutdownHook(new Thread(() -> { System.out.println("child hook"); System.out.flush(); }));
      System.out.println("ready"); System.out.flush(); Thread.sleep(120000); return;
    }
    for (String sig : new String[] {"TERM", "INT", "HUP", "KILL"}) {
      ProcessBuilder b = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-XX:-UsePerfData", "-Xmx64m", "-cp", System.getProperty("java.class.path"), "Killed", "child"); b.environment().remove("JAVA_TOOL_OPTIONS");
      Process p = b.start(); BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream())); r.readLine();
      new ProcessBuilder("kill", "-" + sig, "" + p.pid()).start().waitFor();
      p.waitFor(60, TimeUnit.SECONDS); System.out.println(sig + " " + p.exitValue() + " " + r.readLine());
    }
  }
}
