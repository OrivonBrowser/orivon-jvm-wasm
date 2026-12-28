// jars: jackson-core-2.23.1.jar jackson-databind-2.23.1.jar jackson-annotations-2.23.jar
// timeout: 120
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.core.type.TypeReference;
import java.util.*;

public class Jackson {
  public record Item(String name, int count, List<String> tags, Map<String, Double> prices) {}
  public static void main(String[] args) throws Exception {
    ObjectMapper m = new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    List<Item> in = new ArrayList<>(); for (int i = 0; i < 2000; i++) in.add(new Item("n" + i, i, List.of("a", "b"), Map.of("eur", i / 4.0, "usd", i / 2.0)));
    String s = m.writeValueAsString(in); System.out.println(s.length() + " " + s.substring(0, 80));
    List<Item> out = m.readValue(s, new TypeReference<List<Item>>() {}); System.out.println(out.equals(in));
    ObjectNode n = (ObjectNode) m.readTree("{\"z\":[1,2.5,null,true],\"e\":\"\\u4e16\"}"); n.put("added", 1L << 40); System.out.println(n);
    System.out.println(m.writerWithDefaultPrettyPrinter().writeValueAsString(out.get(3)));
  }
}
