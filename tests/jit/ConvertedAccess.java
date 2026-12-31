import java.lang.foreign.*;
import java.lang.invoke.*;
import java.nio.ByteOrder;
// Accesses by a VarHandle whose arguments or results are of other types than the variable's: an int for a long, a long out of an
// int, an Object out of a long. Such a call converts by asType, and what does the access takes other values than the call has. A
// compiler that copies the one into the other makes a module that the engine refuses, and the loop is interpreted for good:
// run.sh fails a program of which any module was refused. Each loop is hot, and prints what its accesses gave.
// release: 22
public class ConvertedAccess {
  volatile long wide; int narrow; double real; float half; byte tiny; short little; char letter; boolean flag; Object any = "a"; String text = "ab";
  static long shared; static int count;
  static final VarHandle WIDE, NARROW, REAL, HALF, TINY, LITTLE, LETTER, FLAG, ANY, TEXT, SHARED, COUNT;
  static final VarHandle INTS = MethodHandles.arrayElementVarHandle(int[].class), LONGS = MethodHandles.arrayElementVarHandle(long[].class), STRINGS = MethodHandles.arrayElementVarHandle(String[].class);
  static final VarHandle VIEW = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.nativeOrder()), PART = ValueLayout.JAVA_INT.varHandle();
  static {
    try {
      var l = MethodHandles.lookup(); Class<?> c = ConvertedAccess.class;
      WIDE = l.findVarHandle(c, "wide", long.class); NARROW = l.findVarHandle(c, "narrow", int.class); REAL = l.findVarHandle(c, "real", double.class); HALF = l.findVarHandle(c, "half", float.class);
      TINY = l.findVarHandle(c, "tiny", byte.class); LITTLE = l.findVarHandle(c, "little", short.class); LETTER = l.findVarHandle(c, "letter", char.class); FLAG = l.findVarHandle(c, "flag", boolean.class);
      ANY = l.findVarHandle(c, "any", Object.class); TEXT = l.findVarHandle(c, "text", String.class);
      SHARED = l.findStaticVarHandle(c, "shared", long.class); COUNT = l.findStaticVarHandle(c, "count", int.class);
    } catch (ReflectiveOperationException e) { throw new Error(e); }
  }
  interface Loop { long run(ConvertedAccess c, int from, int to); }

  // A state taken with int constants around a computation, as a lock of one's own does it.
  static long state(ConvertedAccess c, int from, int to) {
    long s = 0;
    for (int i = from; i < to; i++) {
      if (!WIDE.compareAndSet(c, 0, 1)) throw new IllegalStateException();
      s = s * 31 + c.wide + i;
      WIDE.setVolatile(c, 0L);
    }
    return s;
  }
  // The same below one more method, which is itself copied into the loop.
  boolean take(int was, int is) { return WIDE.compareAndSet(this, was, is); }
  static long below(ConvertedAccess c, int from, int to) { long s = 0; for (int i = from; i < to; i++) { if (c.take(0, 1)) s += i; if (!c.take(1, 0)) s -= 7; } return s; }
  static long intoLong(ConvertedAccess c, int from, int to) { long s = 0; for (int i = from; i < to; i++) { WIDE.set(c, i); s = s * 31 + (long) WIDE.get(c); s += (long) WIDE.getAndAdd(c, i & 7); s ^= (long) WIDE.getAndSet(c, (short) i); } c.wide = 0; return s; }
  static long intoDouble(ConvertedAccess c, int from, int to) { double s = 0; for (int i = from; i < to; i++) { REAL.set(c, i); s += (double) REAL.get(c); REAL.setVolatile(c, i * 0.5f); s += (double) REAL.getAcquire(c); REAL.setRelease(c, (long) i << 20); s -= (double) REAL.getOpaque(c); } return Double.doubleToLongBits(s); }
  static long intoFloat(ConvertedAccess c, int from, int to) { double s = 0; for (int i = from; i < to; i++) { HALF.set(c, i); s += (double) HALF.get(c); HALF.setVolatile(c, (long) i * 3); s += (float) HALF.getVolatile(c); } return Double.doubleToLongBits(s); }
  static long outOfInt(ConvertedAccess c, int[] a, int from, int to) { long s = 0; for (int i = from; i < to; i++) { INTS.setVolatile(a, i & 63, i * 7); s = s * 31 + (long) INTS.get(a, i & 63); s += (long) (double) INTS.getVolatile(a, i & 63); } return s; }
  static long outOfNarrow(ConvertedAccess c, int from, int to) {
    long s = 0;
    for (int i = from; i < to; i++) {
      c.tiny = (byte) i; c.little = (short) (i * 31); c.letter = (char) (i * 77); c.flag = (i & 3) == 0;
      s = s * 31 + (int) TINY.get(c) + (long) TINY.getVolatile(c) + (int) LITTLE.get(c) + (long) LITTLE.getAcquire(c) + (int) LETTER.get(c) + (long) LETTER.getVolatile(c) + ((boolean) FLAG.get(c) ? 5 : 3);
      s = s * 31 + (byte) TINY.get(c) + (short) LITTLE.get(c) + (char) LETTER.get(c);
      if (FLAG.compareAndSet(c, true, false)) s++;
    }
    return s;
  }
  static long boxed(ConvertedAccess c, int from, int to) {
    long s = 0;
    for (int i = from; i < to; i++) {
      WIDE.set(c, (Long) (long) i); Object o = WIDE.get(c); s = s * 31 + o.hashCode();
      NARROW.set(c, (Object) (i & 63)); Object p = NARROW.getVolatile(c); s = s * 31 + (Integer) p;
      REAL.set(c, (Double) (i * 0.25)); Object q = REAL.getAcquire(c); s = s * 31 + q.hashCode();
      if (NARROW.compareAndSet(c, (Integer) (i & 63), (Object) 9)) s++;
    }
    c.wide = 0; return s;
  }
  static long references(ConvertedAccess c, String[] a, int from, int to) { long s = 0; for (int i = from; i < to; i++) { ANY.set(c, "abc"); s += ((String) ANY.get(c)).length(); TEXT.set(c, (Object) "abcd"); Object o = TEXT.getVolatile(c); s = s * 31 + ((String) o).length(); STRINGS.set(a, i & 7, (Object) "x"); s += ((CharSequence) STRINGS.get(a, i & 7)).length(); } return s; }
  static long statics(ConvertedAccess c, int from, int to) { long s = 0; for (int i = from; i < to; i++) { SHARED.set(i); s = s * 31 + (long) SHARED.get(); if (SHARED.compareAndSet(i, i + 1)) s++; COUNT.set((short) i); s += (long) COUNT.getVolatile(); } return s; }
  // What was there is not taken.
  static long dropped(ConvertedAccess c, long[] a, int from, int to) { for (int i = from; i < to; i++) { SHARED.getAndAdd(1); SHARED.getAndAdd(2L); LONGS.getAndSet(a, i & 7, i); LONGS.getAndAdd(a, i & 7, (long) i); COUNT.getAndAdd(1); } return shared + count + a[3]; }
  // The place of a view, or of a segment, is a long, and an int is given.
  static long views(ConvertedAccess c, byte[] b, MemorySegment m, int from, int to) { long s = 0; for (int i = from; i < to; i++) { VIEW.set(b, (i & 7) * 8, i); s = s * 31 + (long) VIEW.get(b, (i & 7) * 8); PART.set(m, (i & 7) * 4, i); s = s * 31 + (long) PART.get(m, (i & 7) * 4); s += (int) PART.getVolatile(m, (long) (i & 7) * 4); } return s; }
  // One place that sees a handle which fits and one that does not, by turns.
  static long turns(ConvertedAccess c, int from, int to) { long s = 0; for (int i = from; i < to; i++) { VarHandle h = (i & 1) == 0 ? NARROW : WIDE; h.set(c, i); s = s * 31 + (long) h.get(c); s += (int) ((i & 1) == 0 ? h : COUNT_OF).get(c); } c.wide = 0; return s; }
  static final VarHandle COUNT_OF; static { try { COUNT_OF = MethodHandles.lookup().findVarHandle(ConvertedAccess.class, "narrow", int.class); } catch (ReflectiveOperationException e) { throw new Error(e); } }

  // Each kind of call once with the types of its variable: what calls the access itself is made ready then, and the converted calls find it.
  static void exact(ConvertedAccess c, int[] a, long[] b, String[] t, byte[] bytes, MemorySegment m) {
    NARROW.set(c, 1); long s = (int) NARROW.get(c) + (int) NARROW.getAndAdd(c, 1) + (int) NARROW.getAndSet(c, 1); if (NARROW.compareAndSet(c, 1, 2)) s++;
    WIDE.set(c, 1L); s += (long) WIDE.get(c) + (long) WIDE.getAndAdd(c, 1L) + (long) WIDE.getAndSet(c, 1L); if (WIDE.compareAndSet(c, 1L, 0L)) s++;
    REAL.set(c, 1.0); s += (long) (double) REAL.get(c); HALF.set(c, 1f); s += (long) (float) HALF.get(c); ANY.set(c, "b"); s += ANY.get(c).hashCode(); TEXT.compareAndSet(c, "b", "c");
    INTS.set(a, 1, 1); s += (int) INTS.get(a, 1) + (int) INTS.getAndAdd(a, 1, 1); LONGS.set(b, 1, 1L); s += (long) LONGS.get(b, 1) + (long) LONGS.getAndAdd(b, 1, 1L); STRINGS.set(t, 1, "d"); s += ((String) STRINGS.get(t, 1)).length();
    COUNT.set(1); s += (int) COUNT.get() + (int) COUNT.getAndAdd(1); if (COUNT.compareAndSet(2, 0)) s++; SHARED.set(1L); s += (long) SHARED.get() + (long) SHARED.getAndAdd(1L); if (SHARED.compareAndSet(2L, 0L)) s++;
    VIEW.set(bytes, 0, 1L); s += (long) VIEW.get(bytes, 0); PART.set(m, 0L, 1); s += (int) PART.get(m, 0L); c.narrow = 0; b[1] = 0;
    if (s == 0) System.out.println("nothing");
  }
  static void hot(String name, Loop l) {
    ConvertedAccess c = new ConvertedAccess(); long s = 0;
    for (int r = 0; r < 40; r++) s = s * 1000003 + l.run(c, r * 200, r * 200 + 200);
    s = s * 1000003 + l.run(c, 0, 20_000);
    System.out.println(name + " " + Long.toHexString(s));
  }
  public static void main(String[] x) {
    int[] ints = new int[64]; long[] longs = new long[8]; String[] strings = new String[8]; byte[] bytes = new byte[64]; MemorySegment m = Arena.global().allocate(64, 8);
    for (int i = 0; i < 3; i++) exact(new ConvertedAccess(), ints, longs, strings, bytes, m);
    hot("a state taken with ints", ConvertedAccess::state);
    hot("in a method below", ConvertedAccess::below);
    hot("into a long", ConvertedAccess::intoLong);
    hot("into a double", ConvertedAccess::intoDouble);
    hot("into a float", ConvertedAccess::intoFloat);
    hot("out of an int", (c, f, t) -> outOfInt(c, ints, f, t));
    hot("out of narrow ones", ConvertedAccess::outOfNarrow);
    hot("boxes", ConvertedAccess::boxed);
    hot("references", (c, f, t) -> references(c, strings, f, t));
    hot("static ones", ConvertedAccess::statics);
    hot("results dropped", (c, f, t) -> dropped(c, longs, f, t));
    hot("views and segments", (c, f, t) -> views(c, bytes, m, f, t));
    hot("two handles by turns", ConvertedAccess::turns);
  }
}
