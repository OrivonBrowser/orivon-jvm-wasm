// exit: 7
public class ExitHooks {
  public static void main(String[] args) {
    Runtime.getRuntime().addShutdownHook(new Thread(() -> { try { Runtime.getRuntime().addShutdownHook(new Thread()); } catch (IllegalStateException e) { System.out.println("too late to add"); } }));
    new Thread(() -> { while (true) Thread.onSpinWait(); }).start();
    System.exit(7);
  }
}
