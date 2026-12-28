public class Exceptions {
  static class Mine extends Exception { Mine(String m, Throwable c) { super(m, c); } }
  static class Res implements AutoCloseable { final String n; Res(String n) { this.n = n; } public void close() { System.out.println("close " + n); throw new IllegalStateException("closing " + n); } }
  static void deep(int n) throws Mine { if (n == 0) { try { Object o = null; o.hashCode(); } catch (NullPointerException e) { throw new Mine("wrapped", e); } } else deep(n - 1); }
  @SuppressWarnings("finally")
  static int finallyWins() { try { return 1; } finally { return 2; } }
  public static void main(String[] args) {
    try { deep(3); } catch (Mine e) { System.out.println(e.getMessage() + " <- " + e.getCause().getClass().getName()); }
    try (Res a = new Res("a"); Res b = new Res("b")) { throw new RuntimeException("body"); }
    catch (RuntimeException e) { System.out.println(e.getMessage() + " suppressed=" + e.getSuppressed().length); for (Throwable t : e.getSuppressed()) System.out.println("  " + t.getMessage()); }
    System.out.println(finallyWins());
    int[] a = new int[2];
    try { a[5] = 1; } catch (ArrayIndexOutOfBoundsException e) { System.out.println(e.getMessage()); }
    try { Object o = "x"; Integer i = (Integer) o; } catch (ClassCastException e) { System.out.println("cast"); }
    try { System.out.println(1 / (a.length - 2)); } catch (ArithmeticException e) { System.out.println(e); }
    try { Object[] s = new String[1]; s[0] = 1; } catch (ArrayStoreException e) { System.out.println(e); }
    try { new int[-1].clone(); } catch (NegativeArraySizeException e) { System.out.println(e); }
    try { throw new Error("custom"); } catch (Throwable t) { System.out.println(t); }
  }
}
