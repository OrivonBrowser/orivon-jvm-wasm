// release: 27
// timeout: 240
// Threads that have compiled code and then wait, in a lock, asleep and in a native, while more methods go than the list of places that are free again tells of (half of 65,536):
// they have to give up all they had, or they would run there what was there before. What they call when they come back is in the very places of what they called at first.
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class Away {
  static volatile Slots.Made[] now;
  static int calls() { int wrong = 0; Slots.Made[] all = now; for (int r = 0; r < 3; r++) for (int i = 0; i < all.length; i++) if (!all[i].right(i + r, 300)) wrong++; return wrong; }
  public static void main(String[] args) throws Exception {
    Slots.Made[] first = new Slots.Made[60]; for (int i = 0; i < first.length; i++) first[i] = Slots.make(i); now = first; first = null;
    CountDownLatch ready = new CountDownLatch(4), back = new CountDownLatch(1); List<Thread> all = new ArrayList<>(); int[] wrong = new int[4]; Object lock = new Object();
    ServerSocket server = new ServerSocket(0, 5, InetAddress.getLoopbackAddress());
    for (int t = 0; t < 4; t++) { int id = t; Thread x = new Thread(() -> { try {
      wrong[id] = calls(); ready.countDown();
      switch (id) { case 0 -> back.await(); case 1 -> { synchronized (lock) { } } case 2 -> server.accept().close(); case 3 -> { try { Thread.sleep(600_000); } catch (InterruptedException e) { } } }
      wrong[id] += calls(); } catch (Throwable e) { e.printStackTrace(); wrong[id] += 1000; } }); all.add(x); }
    synchronized (lock) {
      for (Thread t : all) t.start(); ready.await(); now = null;
      // 36,000 methods, each compiled, 6,000 at a time.
      int made = 0; for (int round = 0; round < 6; round++) { List<Slots.Made> some = new ArrayList<>(); for (int i = 0; i < 240; i++) { Slots.Made m = Slots.make(1000 + made++); some.add(m); if (!m.right(3, 210)) System.out.println("wrong at " + i); } some = null; System.gc(); System.gc(); }
      // A place is free once a safepoint has passed since somebody asked for one.
      for (int i = 0; i < 4; i++) { if (!Slots.make(8000 + i).right(5, 210)) System.out.println("wrong between"); System.gc(); }
      Slots.Made[] last = new Slots.Made[60]; for (int i = 0; i < last.length; i++) { last[i] = Slots.make(9000 + i); if (!last[i].right(1, 300)) System.out.println("wrong now"); } now = last; System.out.println("made " + made * Slots.EACH);
    }
    back.countDown(); new Socket(server.getInetAddress(), server.getLocalPort()).close(); all.get(3).interrupt();
    for (Thread t : all) t.join(); System.out.println("wrong " + Arrays.toString(wrong));
  }
}
