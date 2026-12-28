// exit: 143
public class Term {
  public static void main(String[] args) throws Exception {
    Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("hook on SIGTERM")));
    System.out.println("sending"); System.out.flush();
    new ProcessBuilder("kill", "-TERM", "" + ProcessHandle.current().pid()).start();
    Thread.sleep(60000); System.out.println("not ended");
  }
}
