import java.util.*;
import java.util.function.*;
import java.util.stream.*;

public class LambdasRecords {
  sealed interface Shape permits Circle, Square {}
  record Circle(double r) implements Shape {}
  record Square(double s) implements Shape {}
  record Pair<A, B>(A a, B b) { Pair { Objects.requireNonNull(a); } }
  enum Color { RED, GREEN, BLUE }
  public static void main(String[] args) {
    List<Shape> shapes = List.of(new Circle(1), new Square(2));
    for (Shape s : shapes) {
      String d = s instanceof Circle c ? "circle " + c.r() : "square " + ((Square) s).s();
      System.out.println(d + " " + s);
    }
    System.out.println(new Pair<>("x", 2).equals(new Pair<>("x", 2)) + " " + new Pair<>("x", 2).hashCode());
    try { new Pair<>(null, 1); } catch (NullPointerException e) { System.out.println("npe"); }
    Function<Integer, Integer> sq = x -> x * x, inc = x -> x + 1;
    System.out.println(sq.andThen(inc).apply(5) + " " + sq.compose(inc).apply(5));
    System.out.println(IntStream.range(0, 100).filter(i -> i % 7 == 0).mapToObj(Integer::toString).collect(Collectors.joining(",")));
    System.out.println(Stream.of("b", "a", "c", "a").sorted().distinct().toList());
    System.out.println(IntStream.range(0, 100000).parallel().mapToLong(i -> i).sum());
    Map<Integer, List<String>> g = Stream.of("aa", "b", "cc", "ddd").collect(Collectors.groupingBy(String::length, TreeMap::new, Collectors.toList()));
    System.out.println(g);
    Color c = Color.valueOf("GREEN");
    System.out.println(switch (c) { case RED -> 1; case GREEN -> 2; case BLUE -> 3; });
    System.out.println(new EnumMap<Color, Integer>(Map.of(Color.BLUE, 1, Color.RED, 2)));
    for (String s : new String[] {"Aa", "BB", "zz"}) switch (s) { case "Aa": System.out.print("1"); break; case "BB": System.out.print("2"); break; default: System.out.print("?"); }
    System.out.println();
  }
}
