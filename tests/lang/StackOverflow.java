public class StackOverflow {
  static int depth;
  static void down() { depth++; down(); }
  static void mutual(int n) { other(n + 1); }
  static void other(int n) { mutual(n + 1); }
  public static void main(String[] args) throws Exception {
    for (int round = 0; round < 3; round++) {
      depth = 0;
      try { down(); } catch (StackOverflowError e) { System.out.println("caught " + (depth > 500)); }
    }
    try { mutual(0); } catch (StackOverflowError e) { System.out.println("mutual caught " + (e.getStackTrace().length > 100)); }
    Object[] got = new Object[1];
    Thread t = new Thread(null, () -> { try { down(); } catch (StackOverflowError e) { got[0] = "in a thread"; } }, "small", 256 * 1024);
    t.start(); t.join(); System.out.println(got[0]);
    System.out.println("still running");
  }
}
