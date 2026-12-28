// vm: -Xmx128m
// timeout: 120
import java.util.*;

public class ObjectGraph {
  record Node(int v, Node l, Node r) {}
  static Node tree(int d) { return d == 0 ? null : new Node(d, tree(d - 1), tree(d - 1)); }
  static long sum(Node n) { return n == null ? 0 : n.v() + sum(n.l()) + sum(n.r()); }
  public static void main(String[] args) {
    Node old = tree(16);
    for (int i = 0; i < 300; i++) { Node t = tree(12); if (sum(t) != sum(tree(12))) throw new AssertionError(); }
    System.out.println(sum(old));
    Map<Integer, String> m = new HashMap<>(); for (int i = 0; i < 1_000_000; i++) { m.put(i, "v" + i); if (i >= 1000) m.remove(i - 1000); }
    System.out.println(m.size() + " " + m.get(999_999));
    Set<String> interned = new HashSet<>(); for (int i = 0; i < 100000; i++) interned.add(("s" + i).intern());
    System.out.println(interned.size());
    System.gc(); System.out.println(sum(old));
  }
}
