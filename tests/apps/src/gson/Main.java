import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import java.util.*;
public class Main {
    static class Node { String n; List<Node> kids = new ArrayList<>(); double v; Node() {} Node(String n, double v) { this.n = n; this.v = v; } }
    static Node tree(int d, int i) { Node n = new Node("n" + i, i / 3.0); if (d > 0) for (int k = 0; k < 4; k++) n.kids.add(tree(d - 1, i * 4 + k)); return n; }
    public static void main(String[] a) {
        var g = new GsonBuilder().setPrettyPrinting().create();
        String s = g.toJson(tree(6, 1));
        for (int k = 0; k < 5; k++) s = g.toJson(g.fromJson(s, Node.class));
        System.out.println(s.length() + " " + s.hashCode());
        Map<String, List<Integer>> m = g.fromJson("{\"b\":[2,3],\"a\":[1]}", new TypeToken<TreeMap<String, List<Integer>>>() {}.getType());
        System.out.println(m + " " + JsonParser.parseString("[1,2.5,\"x\",null]"));
    }
}
