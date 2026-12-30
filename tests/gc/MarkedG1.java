// vm: -Xmx200m -XX:+UseG1GC -XX:+ExplicitGCInvokesConcurrent
// timeout: 120
import java.lang.ref.WeakReference;

// G1 marks what is reachable while the program goes on, and has to be told of a reference that is written over and of a referent that is taken. If it is not, an object
// in use counts as gone: its weak reference is empty while a strong one still leads to it. So one thread asks for a cycle, and this one meanwhile exchanges the
// places of old objects in a long array and takes others that only weak references lead to; then every object has to be at the end of its own weak reference.
public class MarkedG1 {
    static final class Node { final int id; WeakReference<Node> own; Node next; Node(int id) { this.id = id; own = new WeakReference<>(this); } }
    static final int COUNT = 200_000;
    static int seed = 1;
    static int random(int n) { seed = seed * 1103515245 + 12345; return (seed >>> 8) % n; }
    static void exchange(Node[] a, int i, int j) { Node x = a[i]; a[i] = a[j]; a[j] = x; }
    /** Between small arrays, which are marked at one time or another all through the cycle. */
    static void cross(Node[] a, Node[] b) { Node x = a[0]; a[0] = b[1]; b[1] = x; }
    static void link(Node a, Node b) { Node x = a.next; a.next = b.next; b.next = x; }
    /** Two runs of the array change places, by way of a third. */
    static final Node[] aside = new Node[64];
    static void copy(Node[] a, int i, int j, int n) { System.arraycopy(a, i, aside, 0, n); System.arraycopy(a, j, a, i, n); System.arraycopy(aside, 0, a, j, n); }
    static Node take(WeakReference<Node> w) { return w.get(); }
    static int gone(Node[] a) { int gone = 0; for (Node n : a) if (n != null) { if (!n.own.refersTo(n)) gone++; if (n.next != null && !n.next.own.refersTo(n.next)) gone++; } return gone; }

    public static void main(String[] args) throws Exception {
        Node[] places = new Node[COUNT];
        for (int i = 0; i < COUNT; i++) { places[i] = new Node(i); places[i].next = new Node(-i); }
        Node[][] cells = new Node[COUNT / 2][]; for (int i = 0; i < cells.length; i++) cells[i] = new Node[] { new Node(i), new Node(-i) };
        // Hot, before any of it counts.
        for (int i = 0; i < 50_000; i++) { exchange(places, random(COUNT), random(COUNT)); link(places[random(COUNT)], places[random(COUNT)]); take(places[i].own); cross(cells[random(cells.length)], cells[random(cells.length)]); if (i % 16 == 0) copy(places, random(COUNT / 2 - 64), COUNT / 2 + random(COUNT / 2 - 64), 64); }
        int lost = 0, taken = 0;
        for (int cycle = 0; cycle < 10; cycle++) {
            Node[] held = new Node[COUNT / 4]; @SuppressWarnings("unchecked") WeakReference<Node>[] weak = new WeakReference[held.length];
            for (int i = 0; i < held.length; i++) weak[i] = (held[i] = new Node(i)).own;
            System.gc(); System.gc();
            for (int i = 0; i < held.length; i++) held[i] = null;
            Thread marks = new Thread(System::gc); marks.start();
            int at = 0; long next = System.nanoTime();
            while (marks.isAlive()) {
                for (int i = 0; i < 200; i++) { exchange(places, random(COUNT), random(COUNT)); link(places[random(COUNT)], places[random(COUNT)]); cross(cells[random(cells.length)], cells[random(cells.length)]); }
                for (int i = 0; i < 20; i++) copy(places, random(COUNT / 2 - 64), COUNT / 2 + random(COUNT / 2 - 64), 64);
                // Spread over the cycle, whose marking begins some time after it was asked for.
                if (System.nanoTime() > next) { next += 1_000_000; for (int i = 0; i < 60 && at < held.length; i++, at++) held[at] = take(weak[at]); }
            }
            marks.join();
            lost += gone(places); for (Node[] c : cells) lost += gone(c); for (int i = 0; i < held.length; i++) if (held[i] != null) { taken++; if (!weak[i].refersTo(held[i])) lost++; }
        }
        System.out.println("lost " + lost + ", taken " + (taken > 0));
        long sum = 0; for (Node n : places) sum += n.id + n.next.id; for (Node[] c : cells) sum += c[0].id + c[1].id; System.out.println("sum " + sum);
    }
}
