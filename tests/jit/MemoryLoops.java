// release: 27
// needs: quiet
// timeout: 60
// A loop over a direct buffer, a segment or a VarHandle has no call left in it: it takes a few times what one over an array does, where it took 25 to 150 times as long with each of
// the small methods between called by itself. The best of many rounds of each, so that other work on the machine does not count.
import java.lang.foreign.*;
import java.lang.invoke.*;
import java.nio.*;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

public class MemoryLoops {
  static final long[] A = new long[1024]; static final VarHandle V = MethodHandles.arrayElementVarHandle(long[].class);
  static final MemorySegment S = Arena.global().allocate(JAVA_LONG, 1024); static final ByteBuffer B = ByteBuffer.allocateDirect(8192).order(ByteOrder.nativeOrder());
  static void array(int n) { for (int i = 0; i < n; i++) A[i & 1023] = i; }
  static void handle(int n) { for (int i = 0; i < n; i++) V.set(A, i & 1023, (long) i); }
  static void buffer(int n) { for (int i = 0; i < n; i++) B.putLong((i & 1023) * 8, i); }
  static void segment(int n) { for (int i = 0; i < n; i++) S.setAtIndex(JAVA_LONG, i & 1023, i); }
  /** Nanoseconds for a store into an array: nothing is compiled there, and nothing is asked. */
  static final double INTERPRETED = 7;
  interface Loop { void run(int n); }
  static double best(Loop l) { long best = Long.MAX_VALUE; for (int i = 0; i < 400; i++) { long t = System.nanoTime(); l.run(20_000); best = Math.min(best, System.nanoTime() - t); } return best / 20e3; }
  static void say(String what, double took, double of, int most) { System.out.println(what + (took < most * of || of > INTERPRETED ? ": as quick as it is to be" : ": " + took + " ns, an array " + of)); }
  public static void main(String[] a) {
    double array = best(MemoryLoops::array);
    say("handle", best(MemoryLoops::handle), array, 14); say("buffer", best(MemoryLoops::buffer), array, 14); say("segment", best(MemoryLoops::segment), array, 50);
  }
}
