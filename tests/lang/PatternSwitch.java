// release: 21
public class PatternSwitch {
  sealed interface E {}
  record Num(int v) implements E {}
  record Add(E l, E r) implements E {}
  record Neg(E e) implements E {}
  static int eval(E e) { return switch (e) { case Num n -> n.v(); case Add(E l, E r) -> eval(l) + eval(r); case Neg(Num(int v)) -> -v; case Neg(E x) -> -eval(x); }; }
  static String kind(Object o) { return switch (o) { case null -> "null"; case Integer i when i > 10 -> "big " + i; case Integer i -> "int " + i; case String s -> "string " + s.length(); case int[] a -> "ints " + a.length; default -> o.getClass().getSimpleName(); }; }
  public static void main(String[] args) {
    System.out.println(eval(new Add(new Num(3), new Neg(new Add(new Num(1), new Neg(new Num(5)))))));
    for (Object o : new Object[] {null, 3, 30, "hello", new int[4], 2.5}) System.out.println(kind(o));
  }
}
