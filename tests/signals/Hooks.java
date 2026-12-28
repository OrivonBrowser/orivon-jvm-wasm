public class Hooks {
  public static void main(String[] args) {
    Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("hook ran")));
    Thread removed = new Thread(() -> System.out.println("not this")); Runtime.getRuntime().addShutdownHook(removed); System.out.println(Runtime.getRuntime().removeShutdownHook(removed));
    System.out.println("main ends");
  }
}
