// release: 27
// timeout: 120
// What a VarHandle, a segment or a buffer does is copied into the loop that asks for it, with the method that one handle reaches: another handle at the same place, one
// that is refused, a segment that is closed or read-only, a place past the end, and an exception that the copied method would have caught give the same answers as ever.
import java.lang.foreign.*;
import java.lang.invoke.*;
import java.nio.*;
import static java.lang.foreign.ValueLayout.*;

public class Accesses {
  static class Cell { int i = 1; volatile long j; String s = "a"; final int fixed = 7; static int shared; byte b; double d; boolean z; }
  static final VarHandle I, J, S, FIXED, SHARED, B, D, Z, INTS = MethodHandles.arrayElementVarHandle(int[].class), LONGS = MethodHandles.arrayElementVarHandle(long[].class),
    VIEW = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.BIG_ENDIAN), LITTLE = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN),
    BUFFER = MethodHandles.byteBufferViewVarHandle(int[].class, ByteOrder.LITTLE_ENDIAN), STRINGS = MethodHandles.arrayElementVarHandle(String[].class);
  static {
    try {
      var l = MethodHandles.lookup();
      I = l.findVarHandle(Cell.class, "i", int.class); J = l.findVarHandle(Cell.class, "j", long.class); S = l.findVarHandle(Cell.class, "s", String.class);
      FIXED = l.findVarHandle(Cell.class, "fixed", int.class); SHARED = l.findStaticVarHandle(Cell.class, "shared", int.class);
      B = l.findVarHandle(Cell.class, "b", byte.class); D = l.findVarHandle(Cell.class, "d", double.class); Z = l.findVarHandle(Cell.class, "z", boolean.class);
    } catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
  }
  interface Body { long run(int i) throws Throwable; }
  static final int N = 6000;
  /** The sum of what a body gives, and how often each kind of exception came. */
  static void loop(String name, Body body) {
    long sum = 0; var thrown = new java.util.TreeMap<String, Integer>();
    for (int i = 0; i < N; i++) try { sum = sum * 31 + body.run(i); } catch (Throwable e) { thrown.merge(e.getClass().getSimpleName(), 1, Integer::sum); }
    System.out.println(name + " " + Long.toHexString(sum) + " " + thrown);
  }
  static long fields(Cell c, int i) {
    I.set(c, i); J.setVolatile(c, (long) i << 33); S.set(c, (i & 1) == 0 ? "even" : "odd"); SHARED.set(i ^ 5); B.set(c, (byte) i); D.set(c, i / 3.0); Z.set(c, (i & 2) != 0);
    return (int) I.get(c) + (long) J.getVolatile(c) + ((String) S.getAcquire(c)).length() + (int) SHARED.get() + (byte) B.get(c) + Double.doubleToLongBits((double) D.get(c)) + ((boolean) Z.get(c) ? 1 : 0) + (int) FIXED.get(c);
  }
  static long changes(Cell c, int i) {
    long t = 0;
    if (I.compareAndSet(c, i % 3, i % 5)) t++;
    t = t * 7 + (int) I.getAndAdd(c, 3) + (int) I.getAndSet(c, i % 3) + (int) I.compareAndExchange(c, i % 3, i);
    t = t * 7 + (long) J.getAndBitwiseOr(c, 1L << (i & 63)); J.setRelease(c, 0L);
    I.compareAndExchange(c, i, 2);                      // whose result nobody takes
    return t;
  }
  static long one(VarHandle h, Object array, int k, int i) { if (h.varType() == int.class) { h.set((int[]) array, k, i); return (int) h.get((int[]) array, k); } h.set((long[]) array, k, (long) -i); return (long) h.get((long[]) array, k); }
  static long same(VarHandle h, byte[] bytes, int k, long v) { h.set(bytes, k, v); return (long) h.get(bytes, k); }
  static long put(MemorySegment s, long at, long v) { s.setAtIndex(JAVA_LONG, at, v); return s.getAtIndex(JAVA_LONG, at); }
  static long caught(MemorySegment s, long at, long v) { try { s.set(JAVA_INT, at, (int) v); return s.get(JAVA_INT, at); } catch (IndexOutOfBoundsException e) { return -1; } catch (IllegalStateException e) { return -2; } finally { done++; } }
  static long done;
  /** Small enough to be copied, and it catches: `most` says how often. */
  static int quotient(int a, int b) { try { return a / b; } catch (ArithmeticException e) { return -7; } }
  static int at(int[] a, int k) { try { return a[k]; } catch (ArrayIndexOutOfBoundsException e) { return k; } finally { done++; } }
  static int kept(int[] a, int k) { try { a[0] = k; return a[k]; } catch (ArrayIndexOutOfBoundsException e) { return a[0] * 2; } }
  static int length(Object o) { try { return ((String) o).length(); } catch (ClassCastException e) { return -1; } catch (NullPointerException e) { return -2; } }

  public static void main(String[] a) throws Throwable {
    Cell c = new Cell(); int[] ints = new int[16]; long[] longs = new long[16]; byte[] bytes = new byte[64]; String[] strings = new String[4]; ByteBuffer direct = ByteBuffer.allocateDirect(128).order(ByteOrder.nativeOrder()), heap = ByteBuffer.allocate(128), odd = direct.duplicate().position(1).slice();
    for (int round = 0; round < 2; round++) {
      loop("fields", i -> fields(c, i));
      loop("no object", i -> fields(i % 50 == 49 ? null : c, i));
      loop("changes", i -> changes(c, i));
      loop("a final field", i -> { FIXED.set(c, i); return 1; });
      loop("one array", i -> one(INTS, ints, i & 15, i));
      loop("two kinds of array", i -> one(i % 3 == 0 ? LONGS : INTS, i % 3 == 0 ? longs : ints, i & 15, i));
      loop("past the end", i -> one(INTS, ints, i % 18, i));
      loop("below the start", i -> one(LONGS, longs, i % 18 - 1, i));
      loop("the wrong kind", i -> { Object o = i % 40 == 0 ? longs : ints; return (int) INTS.get((int[]) o, 0); });
      loop("a wrong element", i -> { Object[] o = strings; STRINGS.set(o, i & 3, i % 30 == 0 ? (Object) i : "s" + (i & 7)); return strings[i & 3].length(); });
      loop("both orders", i -> same((i & 64) == 0 ? VIEW : LITTLE, bytes, i % 57, i * 0x123456789L));
      loop("a buffer's view", i -> { BUFFER.set((i & 1) == 0 ? direct : heap, (i & 15) * 4, i); return (int) BUFFER.get((i & 1) == 0 ? direct : heap, (i & 15) * 4); });
      loop("a direct buffer", i -> { direct.putLong(i % 121, i * 77L); return direct.getLong(i % 121) + direct.getInt(i % 125) + direct.getShort(i % 127); });
      loop("a buffer that is not aligned", i -> { odd.putLong(i % 119, i * 77L); odd.putDouble(3, i); return odd.getLong(i % 119) + (long) odd.getDouble(3); });
      loop("past a buffer's end", i -> { direct.putLong(i % 125, i); return direct.getLong(i % 125); });
      loop("the other order", i -> { heap.putLong(i % 121, i); direct.order((i & 1) == 0 ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN).putInt(0, i); return heap.getLong(i % 121) + direct.getInt(0); });
      direct.order(ByteOrder.nativeOrder());
      loop("a buffer that is read-only", i -> { direct.asReadOnlyBuffer().putLong(0, i); return 1; });
      try (Arena arena = Arena.ofConfined(); Arena other = Arena.ofShared()) {
        MemorySegment n = arena.allocate(JAVA_LONG, 16), h = MemorySegment.ofArray(new long[16]), shared = other.allocate(JAVA_LONG, 16), read = n.asReadOnly();
        loop("a segment", i -> put(n, i & 15, i));
        loop("three kinds of segment", i -> put(i % 3 == 0 ? n : i % 3 == 1 ? h : shared, i & 15, i));
        loop("past a segment's end", i -> put(n, i % 17, i));
        loop("a segment that is read-only", i -> put(i % 20 == 0 ? read : n, 3, i));
        loop("not aligned", i -> { n.set(JAVA_LONG, i % 9, i); return n.get(JAVA_LONG, i % 9); });
        loop("said to be not aligned", i -> { n.set(JAVA_LONG_UNALIGNED, i % 9, i); return n.get(JAVA_LONG_UNALIGNED, i % 9); });
        loop("caught by the method", i -> caught(n, (i % 40) * 4L, i));
        loop("closed as it runs", i -> { try (Arena brief = Arena.ofConfined()) { MemorySegment s = brief.allocate(8); s.set(JAVA_INT, 0, i); if (i % 10 == 0) brief.close(); return s.get(JAVA_INT, 0); } });
        Throwable[] other1 = new Throwable[1]; long[] was = new long[1];
        Thread t = new Thread(() -> { for (int i = 0; i < 3000; i++) try { was[0] += put(n, 0, i); } catch (Throwable e) { other1[0] = e; was[0]--; } }); t.start(); t.join();
        System.out.println("another thread " + was[0] + " " + other1[0].getClass().getSimpleName());
      }
      loop("caught quotients", i -> quotient(i, i % 7));
      loop("caught places", i -> at(ints, i % 20));
      loop("caught after a write", i -> kept(ints, i % 20) + ints[0]);
      loop("caught casts", i -> length(i % 5 == 0 ? null : i % 5 == 1 ? (Object) i : "abc"));
    }
    System.out.println("done " + done);
  }
}
