// A volatile or atomic access by Unsafe at an address that is no multiple of its size: x86 does it, WebAssembly cannot. It is done, or refused by an
// InternalError, and Java goes on; plain accesses there are done.
// release: 11
// vm: --sun-misc-unsafe-memory-access=allow
import java.lang.reflect.Field;

public class Misaligned {
  static final sun.misc.Unsafe U; static final long BASE;
  static { try { Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true); U = (sun.misc.Unsafe) f.get(null); } catch (Exception e) { throw new Error(e); } BASE = U.arrayBaseOffset(byte[].class); }
  interface Access { long run(Object o, long at); }
  static void check(String what, int size, boolean atomic, Access a) {
    byte[] b = new byte[64]; long wrong = 0, base = (BASE + 7) / 8 * 8;
    for (int i = 0; i < 20000; i++) {
      long at = base + (i < 5000 ? i % 2 * size : i % 17);
      java.util.Arrays.fill(b, (byte) 0); b[(int) (at - BASE)] = 5;
      try { if (a.run(b, at) != 5) wrong++; } catch (InternalError e) { if (!atomic || at % size == 0) wrong++; }
    }
    System.out.println(what + ": wrong " + wrong);
  }
  public static void main(String[] args) {
    check("getInt", 4, false, (o, at) -> U.getInt(o, at));
    check("getLong", 8, false, (o, at) -> U.getLong(o, at));
    check("getIntVolatile", 4, true, (o, at) -> U.getIntVolatile(o, at));
    check("getLongVolatile", 8, true, (o, at) -> U.getLongVolatile(o, at));
    check("getShortVolatile", 2, true, (o, at) -> U.getShortVolatile(o, at));
    check("getCharVolatile", 2, true, (o, at) -> U.getCharVolatile(o, at));
    check("getByteVolatile", 1, true, (o, at) -> U.getByteVolatile(o, at));
    check("putIntVolatile", 4, true, (o, at) -> { U.putIntVolatile(o, at, 5); return U.getInt(o, at); });
    check("putLongVolatile", 8, true, (o, at) -> { U.putLongVolatile(o, at, 5); return U.getLong(o, at); });
    check("compareAndSwapInt", 4, true, (o, at) -> U.compareAndSwapInt(o, at, 5, 6) && U.getInt(o, at) == 6 ? 5 : 0);
    check("compareAndSwapLong", 8, true, (o, at) -> U.compareAndSwapLong(o, at, 5, 6) && U.getLong(o, at) == 6 ? 5 : 0);
    check("getAndAddInt", 4, true, (o, at) -> U.getAndAddInt(o, at, 3));
    check("getAndSetLong", 8, true, (o, at) -> U.getAndSetLong(o, at, 3));
  }
}
