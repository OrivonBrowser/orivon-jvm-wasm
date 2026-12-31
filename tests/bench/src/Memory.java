import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/** Loops over memory that is reached through many small methods, and the same loop over an array: what the depth of copied methods is for. */
class Memory {
  static final int SIZE = 1024, MASK = SIZE - 1;
  static final MemorySegment NATIVE = Arena.global().allocate(JAVA_LONG, SIZE), HEAP = MemorySegment.ofArray(new long[SIZE]);
  static final ByteBuffer DIRECT = ByteBuffer.allocateDirect(SIZE * 8).order(ByteOrder.nativeOrder());
  static final VarHandle ELEMENT = MethodHandles.arrayElementVarHandle(long[].class);
  static final long[] ARRAY = new long[SIZE];

  static long setNative(int n) { for (int i = 0; i < n; i++) NATIVE.setAtIndex(JAVA_LONG, i & MASK, i); return NATIVE.getAtIndex(JAVA_LONG, 5); }
  static long getNative(int n) { long t = 0; for (int i = 0; i < n; i++) t += NATIVE.getAtIndex(JAVA_LONG, i & MASK); return t; }
  static long setHeap(int n) { for (int i = 0; i < n; i++) HEAP.setAtIndex(JAVA_LONG, i & MASK, i); return HEAP.getAtIndex(JAVA_LONG, 5); }
  static long putDirect(int n) { for (int i = 0; i < n; i++) DIRECT.putLong((i & MASK) * 8, i); return DIRECT.getLong(40); }
  static long getDirect(int n) { long t = 0; for (int i = 0; i < n; i++) t += DIRECT.getLong((i & MASK) * 8); return t; }
  static long setElement(int n) { for (int i = 0; i < n; i++) ELEMENT.set(ARRAY, i & MASK, (long) i); return ARRAY[5]; }
  static long setArray(int n) { for (int i = 0; i < n; i++) ARRAY[i & MASK] = i; return ARRAY[5]; }

  static void register() {
    int n = 200_000;
    // Each fills what the next reads.
    Bench.add("segment-native-set", n, k -> setNative((int) k));
    Bench.add("segment-native-get", n, k -> { setNative(SIZE); return getNative((int) k); });
    Bench.add("segment-heap-set", n, k -> setHeap((int) k));
    Bench.add("buffer-direct-put", n, k -> putDirect((int) k));
    Bench.add("buffer-direct-get", n, k -> { putDirect(SIZE); return getDirect((int) k); });
    Bench.add("varhandle-array-set", n, k -> setElement((int) k));
    Bench.add("array-set", n, k -> setArray((int) k));
  }
}
