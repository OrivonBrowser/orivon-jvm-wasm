// exit: 1
public class Uncaught {
  public static void main(String[] args) {
    Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("hook after the failure")));
    System.out.println("before"); throw new RuntimeException("not caught");
  }
}
