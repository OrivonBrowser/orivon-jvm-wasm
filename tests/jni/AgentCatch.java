// An agent that is told of a caught exception asks where the frame stands: at the handler, as the event says, not at the throw.
// native: libcatches.so catches.c
// vm: -agentpath:@APP@/libcatches.so
public class AgentCatch {
  static int here(int i) { try { if (i > 0) throw new IllegalStateException("here"); return 0; } catch (IllegalStateException e) { return i + e.getMessage().length(); } }
  static void below(int i) { if (i > 0) throw new IllegalArgumentException("below"); }
  static int above(int i) { int kept = i * 3; try { below(i); return 0; } catch (IllegalArgumentException e) { return kept + e.getMessage().length(); } }
  static int last(int i) { try { return 10 / (i - i); } catch (IllegalStateException e) { return 1; } catch (ArithmeticException e) { return i; } finally { i++; } }
  static native void tell(boolean on);
  public static void main(String[] a) {
    tell(true);
    int s = 0;
    for (int i = 1; i <= 2; i++) s += here(i) + above(i) + last(i);
    tell(false);
    System.out.println("sum " + s);
  }
}
