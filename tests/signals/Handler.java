import sun.misc.Signal;
import java.util.concurrent.*;

public class Handler {
  public static void main(String[] args) throws Exception {
    BlockingQueue<String> got = new LinkedBlockingQueue<>();
    for (String n : new String[] {"HUP", "USR2", "INT", "WINCH"}) Signal.handle(new Signal(n), s -> got.add(s.getName() + " " + s.getNumber()));
    for (String n : new String[] {"HUP", "USR2", "INT", "WINCH"}) { Signal.raise(new Signal(n)); System.out.println(got.poll(20, TimeUnit.SECONDS)); }
    try { Signal.handle(new Signal("KILL"), s -> {}); } catch (IllegalArgumentException e) { System.out.println("KILL refused"); }
  }
}
