// release: 21
// timeout: 120
// vm: -Xmn1m -Xmx128m
// args: 3000 4
// Threads change their frames and the heap and go into a native at once, while others collect: a collector that finds a thread in a native has to see all
// that the thread wrote before. `NativeRoots <milliseconds> <threads>`.
import java.lang.reflect.Array;
import java.util.concurrent.atomic.*;

public class NativeRoots {
  static final class Node { final int id; Node next; Object[] kept; Node(int id) { this.id = id; } }
  static final AtomicInteger wrong = new AtomicInteger();
  static volatile boolean stop;
  static volatile Object sink;
  static void bad(String what) { if (wrong.getAndIncrement() < 5) System.out.println(what); }

  /** At each depth new objects are in the frame alone, and in an old object, and the next thing is a native. */
  static int down(int depth, int seed, Node old, int[] one) {
    Node a = new Node(seed), b = new Node(seed + 1);
    old.next = a; old.kept[depth] = b; a.next = b;
    boolean held = Thread.holdsLock(a);
    if (held || a.id != seed || b.id != seed + 1 || a.next != b || old.next != a || old.kept[depth] != b) bad("after holdsLock");
    int sum = depth == 0 ? 0 : down(depth - 1, seed + 2, old, one);
    old.next = b;
    if (Array.getLength(one) != 1) bad("length");
    Node c = old.next, d = (Node) old.kept[depth];
    if (c != b || d.id != seed + 1 || a.id != seed) bad("after getLength");
    return sum + d.id - a.id;
  }
  public static void main(String[] args) throws Exception {
    long end = System.nanoTime() + Long.parseLong(args[0]) * 1_000_000; int threads = Integer.parseInt(args[1]);
    Thread[] t = new Thread[threads];
    for (int i = 0; i < threads; i++) { int me = i; t[i] = new Thread(() -> {
      Node old = new Node(-1); old.kept = new Object[32]; int[] one = { 1 };
      for (int n = me; !stop; n += 64) {
        int depth = n / 64 % 32;
        if (down(depth, n, old, one) != depth + 1) bad("sum");
        if (me == 0) sink = new byte[4000];
      }
    }); t[i].start(); }
    while (System.nanoTime() < end && wrong.get() == 0) Thread.sleep(20);
    stop = true; for (Thread x : t) x.join();
    System.out.println("wrong " + wrong);
  }
}
