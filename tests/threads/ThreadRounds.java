// args: 150 1
import java.util.*;
import java.util.concurrent.*;
/** Threads that all live at once, a number of rounds: `ThreadRounds <threads> <rounds>`. What they hold is what is asked; run.sh starts 150, one round. */
public class ThreadRounds {
    public static void main(String[] a) throws Exception {
        int n = Integer.parseInt(a[0]), rounds = Integer.parseInt(a[1]);
        for (int r = 0; r < rounds; r++) {
            CountDownLatch all = new CountDownLatch(n); List<Thread> t = new ArrayList<>();
            for (int i = 0; i < n; i++) { Thread x = new Thread(() -> { all.countDown(); try { all.await(); } catch (InterruptedException e) { } }); t.add(x); x.start(); }
            for (Thread x : t) x.join();
            System.out.println("round " + r);
        }
    }
}
