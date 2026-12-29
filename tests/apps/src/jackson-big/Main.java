import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
public class Main {
    public record Item(int id, String name, List<String> tags, Map<String, Double> scores, boolean on) {}
    public static void main(String[] a) throws Exception {
        var m = new ObjectMapper();
        var items = new ArrayList<Item>();
        for (int i = 0; i < 2000; i++) items.add(new Item(i, "item \u00e9 " + i, List.of("a" + i % 3, "b"), new TreeMap<>(Map.of("x", i / 7.0, "y", 1e-3 * i)), i % 2 == 0));
        String s = null;
        for (int k = 0; k < 15; k++) { s = m.writeValueAsString(items); items = new ArrayList<>(Arrays.asList(m.readValue(s, Item[].class))); }
        System.out.println(s.length() + " " + s.hashCode() + " " + items.get(1999));
        JsonNode t = m.readTree(s);
        double sum = 0; for (var n : t) sum += n.get("scores").get("x").asDouble();
        System.out.println(sum);
    }
}
