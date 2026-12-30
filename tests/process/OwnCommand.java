import java.nio.file.*;

public class OwnCommand {
  // A program that starts itself again by the command it was started with, as launchers and servers that restart do.
  public static void main(String[] args) throws Exception {
    if (args.length > 0) { System.out.println("started again: " + args[0]); return; }
    String command = ProcessHandle.current().info().command().get();
    System.out.println("java of java.home: " + Files.isSameFile(Path.of(command), Path.of(System.getProperty("java.home"), "bin", "java")));
    System.out.println("named java: " + Path.of(command).getFileName());
    Process p = new ProcessBuilder(command, "-XX:-UsePerfData", "-cp", System.getProperty("java.class.path"), "OwnCommand", "yes").redirectErrorStream(true).start();
    System.out.print(new String(p.getInputStream().readAllBytes())); System.out.println("ended with " + p.waitFor());
  }
}
