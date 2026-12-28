import java.lang.ref.Cleaner;
import java.util.concurrent.*;

public class Cleaners {
  public static void main(String[] args) throws Exception {
    Cleaner c = Cleaner.create(); CountDownLatch run = new CountDownLatch(100);
    for (int i = 0; i < 100; i++) c.register(new Object(), run::countDown);
    for (int i = 0; i < 300 && run.getCount() > 0; i++) { System.gc(); Thread.sleep(10); }
    System.out.println("cleaned " + (100 - run.getCount()));
    Cleaner.Cleanable now = c.register(c, () -> System.out.println("explicit")); now.clean(); now.clean();
  }
}
