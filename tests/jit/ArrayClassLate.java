// Arrays of a class whose array class nobody had made when the method was compiled, in several threads.
public class ArrayClassLate {
  static class Item { } static class Other extends Item { }
  static Object items(boolean array, int n) { Object o = new Other(); return array ? new Other[n] : o; }
  static Object grid(boolean array, int n) { Object o = new Item(); return array ? new Item[n][] : o; }
  static int size(int i) { return i % 300 == 299 ? 5000 : i % 7; }
  public static void main(String[] a) throws Exception {
    for (int i = 0; i < 30000; i++) { items(false, 3); grid(false, 3); }
    Thread[] t = new Thread[4]; long[] sum = new long[4];
    for (int k = 0; k < 4; k++) { int me = k; (t[k] = new Thread(() -> {
      for (int i = 0; i < 40000; i++) {
        Object[] o = (Object[]) items(true, size(i)), g = (Object[]) grid(true, size(i + 1));
        if (o.getClass() != Other[].class || g.getClass() != Item[][].class) sum[me] += 1L << 40;
        for (Object x : o) if (x != null) sum[me] += 1L << 41;
        sum[me] += o.length * 3 + g.length;
        if (o.length > 0) o[0] = new Other();
        try { o[0] = "s"; sum[me] += 1L << 42; } catch (ArrayStoreException | ArrayIndexOutOfBoundsException e) { sum[me]++; }
        try { items(true, -1 - i % 2); } catch (NegativeArraySizeException e) { sum[me] += e.getMessage().length(); }
      }
    })).start(); }
    for (Thread x : t) x.join();
    for (long s : sum) System.out.println(s);
  }
}
