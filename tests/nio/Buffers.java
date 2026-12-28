import java.nio.*;
import java.nio.charset.StandardCharsets;

public class Buffers {
  public static void main(String[] args) {
    ByteBuffer b = ByteBuffer.allocateDirect(64); b.putInt(1).putLong(2).putFloat(3.5f).putDouble(-1).putChar('z').putShort((short) -2);
    System.out.println(b.position() + " " + b.order() + " " + b.isDirect()); b.flip();
    System.out.println(b.getInt() + " " + b.getLong() + " " + b.getFloat() + " " + b.getDouble() + " " + b.getChar() + " " + b.getShort() + " " + b.remaining());
    ByteBuffer le = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN); le.putInt(0x01020304); le.putLong(5, 0x1122334455667788L); System.out.println(le.get(0) + " " + le.get(5) + " " + le.getLong(5));
    System.out.println(ByteOrder.nativeOrder());
    LongBuffer l = ByteBuffer.allocateDirect(80).asLongBuffer(); l.put(new long[] {1, 2, 3}); l.put(9, -1L); System.out.println(l.get(2) + " " + l.get(9) + " " + l.position());
    ByteBuffer u = ByteBuffer.allocateDirect(32); u.position(1); ByteBuffer s = u.slice(); s.putDouble(3, 2.25); System.out.println(u.getDouble(4) + " " + s.capacity());
    try { u.getLong(30); } catch (IndexOutOfBoundsException e) { System.out.println("bounds"); }
    System.out.println(StandardCharsets.UTF_8.decode(StandardCharsets.UTF_8.encode("h\u00e9llo \u4e16")).length());
    System.out.println(ByteBuffer.wrap(new byte[] {1, 2}).compareTo(ByteBuffer.wrap(new byte[] {1, 3})) + " " + ByteBuffer.wrap(new byte[] {1, 2}).equals(ByteBuffer.wrap(new byte[] {1, 2})));
  }
}
