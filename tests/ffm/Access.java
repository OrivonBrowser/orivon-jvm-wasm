// MemorySegment in all its accessors, on heap (of each array type), native and mapped memory, aligned or not, both byte orders,
// VarHandle access modes, bulk operations, and what is refused.
// release: 25
import java.lang.foreign.*;
import java.lang.invoke.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import static java.lang.foreign.ValueLayout.*;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

public class Access {
    static final ValueLayout.OfByte L0 = JAVA_BYTE;
    static long t0(MemorySegment s, int i) { long o = (long) (i % 7) * 1; s.set(L0, o, (byte) (i * 77)); long h = (long) s.get(L0, o); s.setAtIndex(L0, i % 5, (byte) (i * 77)); h = h * 31 + (long) s.getAtIndex(L0, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 1); return h; }
    static final ValueLayout.OfByte L1 = JAVA_BYTE.withByteAlignment(1);
    static long t1(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L1, o, (byte) (i * 77)); long h = (long) s.get(L1, o); s.setAtIndex(L1, i % 5, (byte) (i * 77)); h = h * 31 + (long) s.getAtIndex(L1, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 1); return h; }
    static final ValueLayout.OfByte L2 = JAVA_BYTE.withOrder(ByteOrder.BIG_ENDIAN);
    static long t2(MemorySegment s, int i) { long o = (long) (i % 7) * 1; s.set(L2, o, (byte) (i * 77)); long h = (long) s.get(L2, o); s.setAtIndex(L2, i % 5, (byte) (i * 77)); h = h * 31 + (long) s.getAtIndex(L2, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 1); return h; }
    static final ValueLayout.OfByte L3 = JAVA_BYTE.withOrder(ByteOrder.BIG_ENDIAN).withByteAlignment(1);
    static long t3(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L3, o, (byte) (i * 77)); long h = (long) s.get(L3, o); s.setAtIndex(L3, i % 5, (byte) (i * 77)); h = h * 31 + (long) s.getAtIndex(L3, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 1); return h; }
    static final ValueLayout.OfBoolean L4 = JAVA_BOOLEAN;
    static long t4(MemorySegment s, int i) { long o = (long) (i % 7) * 1; s.set(L4, o, (i & 2) != 0); long h = (s.get(L4, o) ? 1 : 2); s.setAtIndex(L4, i % 5, (i & 2) != 0); h = h * 31 + (s.getAtIndex(L4, i % 5) ? 1 : 2); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 1); return h; }
    static final ValueLayout.OfBoolean L5 = JAVA_BOOLEAN.withByteAlignment(1);
    static long t5(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L5, o, (i & 2) != 0); long h = (s.get(L5, o) ? 1 : 2); s.setAtIndex(L5, i % 5, (i & 2) != 0); h = h * 31 + (s.getAtIndex(L5, i % 5) ? 1 : 2); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 1); return h; }
    static final ValueLayout.OfBoolean L6 = JAVA_BOOLEAN.withOrder(ByteOrder.BIG_ENDIAN);
    static long t6(MemorySegment s, int i) { long o = (long) (i % 7) * 1; s.set(L6, o, (i & 2) != 0); long h = (s.get(L6, o) ? 1 : 2); s.setAtIndex(L6, i % 5, (i & 2) != 0); h = h * 31 + (s.getAtIndex(L6, i % 5) ? 1 : 2); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 1); return h; }
    static final ValueLayout.OfBoolean L7 = JAVA_BOOLEAN.withOrder(ByteOrder.BIG_ENDIAN).withByteAlignment(1);
    static long t7(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L7, o, (i & 2) != 0); long h = (s.get(L7, o) ? 1 : 2); s.setAtIndex(L7, i % 5, (i & 2) != 0); h = h * 31 + (s.getAtIndex(L7, i % 5) ? 1 : 2); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 1); return h; }
    static final ValueLayout.OfChar L8 = JAVA_CHAR;
    static long t8(MemorySegment s, int i) { long o = (long) (i % 7) * 2; s.set(L8, o, (char) (i * 2999)); long h = (long) s.get(L8, o); s.setAtIndex(L8, i % 5, (char) (i * 2999)); h = h * 31 + (long) s.getAtIndex(L8, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 2); return h; }
    static final ValueLayout.OfChar L9 = JAVA_CHAR.withByteAlignment(1);
    static long t9(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L9, o, (char) (i * 2999)); long h = (long) s.get(L9, o); s.setAtIndex(L9, i % 5, (char) (i * 2999)); h = h * 31 + (long) s.getAtIndex(L9, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 2); return h; }
    static final ValueLayout.OfChar L10 = JAVA_CHAR.withOrder(ByteOrder.BIG_ENDIAN);
    static long t10(MemorySegment s, int i) { long o = (long) (i % 7) * 2; s.set(L10, o, (char) (i * 2999)); long h = (long) s.get(L10, o); s.setAtIndex(L10, i % 5, (char) (i * 2999)); h = h * 31 + (long) s.getAtIndex(L10, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 2); return h; }
    static final ValueLayout.OfChar L11 = JAVA_CHAR.withOrder(ByteOrder.BIG_ENDIAN).withByteAlignment(1);
    static long t11(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L11, o, (char) (i * 2999)); long h = (long) s.get(L11, o); s.setAtIndex(L11, i % 5, (char) (i * 2999)); h = h * 31 + (long) s.getAtIndex(L11, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 2); return h; }
    static final ValueLayout.OfShort L12 = JAVA_SHORT;
    static long t12(MemorySegment s, int i) { long o = (long) (i % 7) * 2; s.set(L12, o, (short) (i * -1009)); long h = (long) s.get(L12, o); s.setAtIndex(L12, i % 5, (short) (i * -1009)); h = h * 31 + (long) s.getAtIndex(L12, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 2); return h; }
    static final ValueLayout.OfShort L13 = JAVA_SHORT.withByteAlignment(1);
    static long t13(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L13, o, (short) (i * -1009)); long h = (long) s.get(L13, o); s.setAtIndex(L13, i % 5, (short) (i * -1009)); h = h * 31 + (long) s.getAtIndex(L13, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 2); return h; }
    static final ValueLayout.OfShort L14 = JAVA_SHORT.withOrder(ByteOrder.BIG_ENDIAN);
    static long t14(MemorySegment s, int i) { long o = (long) (i % 7) * 2; s.set(L14, o, (short) (i * -1009)); long h = (long) s.get(L14, o); s.setAtIndex(L14, i % 5, (short) (i * -1009)); h = h * 31 + (long) s.getAtIndex(L14, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 2); return h; }
    static final ValueLayout.OfShort L15 = JAVA_SHORT.withOrder(ByteOrder.BIG_ENDIAN).withByteAlignment(1);
    static long t15(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L15, o, (short) (i * -1009)); long h = (long) s.get(L15, o); s.setAtIndex(L15, i % 5, (short) (i * -1009)); h = h * 31 + (long) s.getAtIndex(L15, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 2); return h; }
    static final ValueLayout.OfInt L16 = JAVA_INT;
    static long t16(MemorySegment s, int i) { long o = (long) (i % 7) * 4; s.set(L16, o, i * 0x0101F1F1); long h = (long) s.get(L16, o); s.setAtIndex(L16, i % 5, i * 0x0101F1F1); h = h * 31 + (long) s.getAtIndex(L16, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 4); return h; }
    static final ValueLayout.OfInt L17 = JAVA_INT.withByteAlignment(1);
    static long t17(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L17, o, i * 0x0101F1F1); long h = (long) s.get(L17, o); s.setAtIndex(L17, i % 5, i * 0x0101F1F1); h = h * 31 + (long) s.getAtIndex(L17, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 4); return h; }
    static final ValueLayout.OfInt L18 = JAVA_INT.withOrder(ByteOrder.BIG_ENDIAN);
    static long t18(MemorySegment s, int i) { long o = (long) (i % 7) * 4; s.set(L18, o, i * 0x0101F1F1); long h = (long) s.get(L18, o); s.setAtIndex(L18, i % 5, i * 0x0101F1F1); h = h * 31 + (long) s.getAtIndex(L18, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 4); return h; }
    static final ValueLayout.OfInt L19 = JAVA_INT.withOrder(ByteOrder.BIG_ENDIAN).withByteAlignment(1);
    static long t19(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L19, o, i * 0x0101F1F1); long h = (long) s.get(L19, o); s.setAtIndex(L19, i % 5, i * 0x0101F1F1); h = h * 31 + (long) s.getAtIndex(L19, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 4); return h; }
    static final ValueLayout.OfLong L20 = JAVA_LONG;
    static long t20(MemorySegment s, int i) { long o = (long) (i % 7) * 8; s.set(L20, o, i * -0x0102030405060708L); long h = (long) s.get(L20, o); s.setAtIndex(L20, i % 5, i * -0x0102030405060708L); h = h * 31 + (long) s.getAtIndex(L20, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 8); return h; }
    static final ValueLayout.OfLong L21 = JAVA_LONG.withByteAlignment(1);
    static long t21(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L21, o, i * -0x0102030405060708L); long h = (long) s.get(L21, o); s.setAtIndex(L21, i % 5, i * -0x0102030405060708L); h = h * 31 + (long) s.getAtIndex(L21, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 8); return h; }
    static final ValueLayout.OfLong L22 = JAVA_LONG.withOrder(ByteOrder.BIG_ENDIAN);
    static long t22(MemorySegment s, int i) { long o = (long) (i % 7) * 8; s.set(L22, o, i * -0x0102030405060708L); long h = (long) s.get(L22, o); s.setAtIndex(L22, i % 5, i * -0x0102030405060708L); h = h * 31 + (long) s.getAtIndex(L22, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 8); return h; }
    static final ValueLayout.OfLong L23 = JAVA_LONG.withOrder(ByteOrder.BIG_ENDIAN).withByteAlignment(1);
    static long t23(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L23, o, i * -0x0102030405060708L); long h = (long) s.get(L23, o); s.setAtIndex(L23, i % 5, i * -0x0102030405060708L); h = h * 31 + (long) s.getAtIndex(L23, i % 5); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 8); return h; }
    static final ValueLayout.OfFloat L24 = JAVA_FLOAT;
    static long t24(MemorySegment s, int i) { long o = (long) (i % 7) * 4; s.set(L24, o, i * -0.625f); long h = Float.floatToRawIntBits(s.get(L24, o)); s.setAtIndex(L24, i % 5, i * -0.625f); h = h * 31 + Float.floatToRawIntBits(s.getAtIndex(L24, i % 5)); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 4); return h; }
    static final ValueLayout.OfFloat L25 = JAVA_FLOAT.withByteAlignment(1);
    static long t25(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L25, o, i * -0.625f); long h = Float.floatToRawIntBits(s.get(L25, o)); s.setAtIndex(L25, i % 5, i * -0.625f); h = h * 31 + Float.floatToRawIntBits(s.getAtIndex(L25, i % 5)); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 4); return h; }
    static final ValueLayout.OfFloat L26 = JAVA_FLOAT.withOrder(ByteOrder.BIG_ENDIAN);
    static long t26(MemorySegment s, int i) { long o = (long) (i % 7) * 4; s.set(L26, o, i * -0.625f); long h = Float.floatToRawIntBits(s.get(L26, o)); s.setAtIndex(L26, i % 5, i * -0.625f); h = h * 31 + Float.floatToRawIntBits(s.getAtIndex(L26, i % 5)); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 4); return h; }
    static final ValueLayout.OfFloat L27 = JAVA_FLOAT.withOrder(ByteOrder.BIG_ENDIAN).withByteAlignment(1);
    static long t27(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L27, o, i * -0.625f); long h = Float.floatToRawIntBits(s.get(L27, o)); s.setAtIndex(L27, i % 5, i * -0.625f); h = h * 31 + Float.floatToRawIntBits(s.getAtIndex(L27, i % 5)); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 4); return h; }
    static final ValueLayout.OfDouble L28 = JAVA_DOUBLE;
    static long t28(MemorySegment s, int i) { long o = (long) (i % 7) * 8; s.set(L28, o, i * 1.0000001e8); long h = Double.doubleToRawLongBits(s.get(L28, o)); s.setAtIndex(L28, i % 5, i * 1.0000001e8); h = h * 31 + Double.doubleToRawLongBits(s.getAtIndex(L28, i % 5)); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 8); return h; }
    static final ValueLayout.OfDouble L29 = JAVA_DOUBLE.withByteAlignment(1);
    static long t29(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L29, o, i * 1.0000001e8); long h = Double.doubleToRawLongBits(s.get(L29, o)); s.setAtIndex(L29, i % 5, i * 1.0000001e8); h = h * 31 + Double.doubleToRawLongBits(s.getAtIndex(L29, i % 5)); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 8); return h; }
    static final ValueLayout.OfDouble L30 = JAVA_DOUBLE.withOrder(ByteOrder.BIG_ENDIAN);
    static long t30(MemorySegment s, int i) { long o = (long) (i % 7) * 8; s.set(L30, o, i * 1.0000001e8); long h = Double.doubleToRawLongBits(s.get(L30, o)); s.setAtIndex(L30, i % 5, i * 1.0000001e8); h = h * 31 + Double.doubleToRawLongBits(s.getAtIndex(L30, i % 5)); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 8); return h; }
    static final ValueLayout.OfDouble L31 = JAVA_DOUBLE.withOrder(ByteOrder.BIG_ENDIAN).withByteAlignment(1);
    static long t31(MemorySegment s, int i) { long o = (long) (i % 23) + 1; s.set(L31, o, i * 1.0000001e8); long h = Double.doubleToRawLongBits(s.get(L31, o)); s.setAtIndex(L31, i % 5, i * 1.0000001e8); h = h * 31 + Double.doubleToRawLongBits(s.getAtIndex(L31, i % 5)); for (int q = 0; q < 4; q++) h = h * 31 + s.get(ValueLayout.JAVA_BYTE, o + q % 8); return h; }
    static final VarHandle V32 = JAVA_BYTE.varHandle();
    static long t32(MemorySegment s, int i) {
        long o = (long) (i % 7) * 1, h = 0;
        V32.set(s, o, (byte) (i * 77));
        V32.setVolatile(s, o, (byte) V32.getVolatile(s, o));
        V32.setRelease(s, o, (byte) V32.getAcquire(s, o));
        V32.setOpaque(s, o, (byte) V32.getOpaque(s, o));
        for (VarHandle.AccessMode m : VarHandle.AccessMode.values()) h = h * 31 + (V32.isAccessModeSupported(m) ? m.ordinal() + 1 : 0);
        
        return h * 31 + (long) (byte) V32.get(s, o);
    }
    static final VarHandle V33 = JAVA_BOOLEAN.varHandle();
    static long t33(MemorySegment s, int i) {
        long o = (long) (i % 7) * 1, h = 0;
        V33.set(s, o, (i & 2) != 0);
        V33.setVolatile(s, o, (boolean) V33.getVolatile(s, o));
        V33.setRelease(s, o, (boolean) V33.getAcquire(s, o));
        V33.setOpaque(s, o, (boolean) V33.getOpaque(s, o));
        for (VarHandle.AccessMode m : VarHandle.AccessMode.values()) h = h * 31 + (V33.isAccessModeSupported(m) ? m.ordinal() + 1 : 0);
        
        return h * 31 + ((boolean) V33.get(s, o) ? 1 : 2);
    }
    static final VarHandle V34 = JAVA_CHAR.varHandle();
    static long t34(MemorySegment s, int i) {
        long o = (long) (i % 7) * 2, h = 0;
        V34.set(s, o, (char) (i * 2999));
        V34.setVolatile(s, o, (char) V34.getVolatile(s, o));
        V34.setRelease(s, o, (char) V34.getAcquire(s, o));
        V34.setOpaque(s, o, (char) V34.getOpaque(s, o));
        for (VarHandle.AccessMode m : VarHandle.AccessMode.values()) h = h * 31 + (V34.isAccessModeSupported(m) ? m.ordinal() + 1 : 0);
        
        return h * 31 + (long) (char) V34.get(s, o);
    }
    static final VarHandle V35 = JAVA_SHORT.varHandle();
    static long t35(MemorySegment s, int i) {
        long o = (long) (i % 7) * 2, h = 0;
        V35.set(s, o, (short) (i * -1009));
        V35.setVolatile(s, o, (short) V35.getVolatile(s, o));
        V35.setRelease(s, o, (short) V35.getAcquire(s, o));
        V35.setOpaque(s, o, (short) V35.getOpaque(s, o));
        for (VarHandle.AccessMode m : VarHandle.AccessMode.values()) h = h * 31 + (V35.isAccessModeSupported(m) ? m.ordinal() + 1 : 0);
        
        return h * 31 + (long) (short) V35.get(s, o);
    }
    static final VarHandle V36 = JAVA_INT.varHandle();
    static long t36(MemorySegment s, int i) {
        long o = (long) (i % 7) * 4, h = 0;
        V36.set(s, o, i * 0x0101F1F1);
        V36.setVolatile(s, o, (int) V36.getVolatile(s, o));
        V36.setRelease(s, o, (int) V36.getAcquire(s, o));
        V36.setOpaque(s, o, (int) V36.getOpaque(s, o));
        for (VarHandle.AccessMode m : VarHandle.AccessMode.values()) h = h * 31 + (V36.isAccessModeSupported(m) ? m.ordinal() + 1 : 0);
        h = h * 31 + (V36.compareAndSet(s, o, i * 0x0101F1F1, (i+1) * 0x0101F1F1) ? 1 : 2);
        h = h * 31 + (long) (int) V36.compareAndExchange(s, o, (int) V36.get(s, o), i * 0x0101F1F1);
        h = h * 31 + (long) (int) V36.getAndSet(s, o, i * 0x0101F1F1);
        h = h * 31 + (long) (int) V36.getAndAdd(s, o, (int) 3);
        h = h * 31 + (long) (int) V36.getAndBitwiseOr(s, o, (int) 5) + (long) (int) V36.getAndBitwiseAnd(s, o, (int) 77) + (long) (int) V36.getAndBitwiseXor(s, o, (int) 99);
        return h * 31 + (long) (int) V36.get(s, o);
    }
    static final VarHandle V37 = JAVA_LONG.varHandle();
    static long t37(MemorySegment s, int i) {
        long o = (long) (i % 7) * 8, h = 0;
        V37.set(s, o, i * -0x0102030405060708L);
        V37.setVolatile(s, o, (long) V37.getVolatile(s, o));
        V37.setRelease(s, o, (long) V37.getAcquire(s, o));
        V37.setOpaque(s, o, (long) V37.getOpaque(s, o));
        for (VarHandle.AccessMode m : VarHandle.AccessMode.values()) h = h * 31 + (V37.isAccessModeSupported(m) ? m.ordinal() + 1 : 0);
        h = h * 31 + (V37.compareAndSet(s, o, i * -0x0102030405060708L, (i+1) * -0x0102030405060708L) ? 1 : 2);
        h = h * 31 + (long) (long) V37.compareAndExchange(s, o, (long) V37.get(s, o), i * -0x0102030405060708L);
        h = h * 31 + (long) (long) V37.getAndSet(s, o, i * -0x0102030405060708L);
        h = h * 31 + (long) (long) V37.getAndAdd(s, o, (long) 3);
        h = h * 31 + (long) (long) V37.getAndBitwiseOr(s, o, (long) 5) + (long) (long) V37.getAndBitwiseAnd(s, o, (long) 77) + (long) (long) V37.getAndBitwiseXor(s, o, (long) 99);
        return h * 31 + (long) (long) V37.get(s, o);
    }
    static final VarHandle V38 = JAVA_FLOAT.varHandle();
    static long t38(MemorySegment s, int i) {
        long o = (long) (i % 7) * 4, h = 0;
        V38.set(s, o, i * -0.625f);
        V38.setVolatile(s, o, (float) V38.getVolatile(s, o));
        V38.setRelease(s, o, (float) V38.getAcquire(s, o));
        V38.setOpaque(s, o, (float) V38.getOpaque(s, o));
        for (VarHandle.AccessMode m : VarHandle.AccessMode.values()) h = h * 31 + (V38.isAccessModeSupported(m) ? m.ordinal() + 1 : 0);
        h = h * 31 + (V38.compareAndSet(s, o, i * -0.625f, (i+1) * -0.625f) ? 1 : 2);
        h = h * 31 + Float.floatToRawIntBits((float) V38.compareAndExchange(s, o, (float) V38.get(s, o), i * -0.625f));
        h = h * 31 + Float.floatToRawIntBits((float) V38.getAndSet(s, o, i * -0.625f));
        return h * 31 + Float.floatToRawIntBits((float) V38.get(s, o));
    }
    static final VarHandle V39 = JAVA_DOUBLE.varHandle();
    static long t39(MemorySegment s, int i) {
        long o = (long) (i % 7) * 8, h = 0;
        V39.set(s, o, i * 1.0000001e8);
        V39.setVolatile(s, o, (double) V39.getVolatile(s, o));
        V39.setRelease(s, o, (double) V39.getAcquire(s, o));
        V39.setOpaque(s, o, (double) V39.getOpaque(s, o));
        for (VarHandle.AccessMode m : VarHandle.AccessMode.values()) h = h * 31 + (V39.isAccessModeSupported(m) ? m.ordinal() + 1 : 0);
        h = h * 31 + (V39.compareAndSet(s, o, i * 1.0000001e8, (i+1) * 1.0000001e8) ? 1 : 2);
        h = h * 31 + Double.doubleToRawLongBits((double) V39.compareAndExchange(s, o, (double) V39.get(s, o), i * 1.0000001e8));
        h = h * 31 + Double.doubleToRawLongBits((double) V39.getAndSet(s, o, i * 1.0000001e8));
        return h * 31 + Double.doubleToRawLongBits((double) V39.get(s, o));
    }
    static final String[] NAMES = {"Byte native aligned", "Byte native unaligned", "Byte be aligned", "Byte be unaligned", "Boolean native aligned", "Boolean native unaligned", "Boolean be aligned", "Boolean be unaligned", "Char native aligned", "Char native unaligned", "Char be aligned", "Char be unaligned", "Short native aligned", "Short native unaligned", "Short be aligned", "Short be unaligned", "Int native aligned", "Int native unaligned", "Int be aligned", "Int be unaligned", "Long native aligned", "Long native unaligned", "Long be aligned", "Long be unaligned", "Float native aligned", "Float native unaligned", "Float be aligned", "Float be unaligned", "Double native aligned", "Double native unaligned", "Double be aligned", "Double be unaligned", "Byte VarHandle", "Boolean VarHandle", "Char VarHandle", "Short VarHandle", "Int VarHandle", "Long VarHandle", "Float VarHandle", "Double VarHandle"};
    static long one(int j, MemorySegment s, int i) { return switch (j) { case 0 -> t0(s, i); case 1 -> t1(s, i); case 2 -> t2(s, i); case 3 -> t3(s, i); case 4 -> t4(s, i); case 5 -> t5(s, i); case 6 -> t6(s, i); case 7 -> t7(s, i); case 8 -> t8(s, i); case 9 -> t9(s, i); case 10 -> t10(s, i); case 11 -> t11(s, i); case 12 -> t12(s, i); case 13 -> t13(s, i); case 14 -> t14(s, i); case 15 -> t15(s, i); case 16 -> t16(s, i); case 17 -> t17(s, i); case 18 -> t18(s, i); case 19 -> t19(s, i); case 20 -> t20(s, i); case 21 -> t21(s, i); case 22 -> t22(s, i); case 23 -> t23(s, i); case 24 -> t24(s, i); case 25 -> t25(s, i); case 26 -> t26(s, i); case 27 -> t27(s, i); case 28 -> t28(s, i); case 29 -> t29(s, i); case 30 -> t30(s, i); case 31 -> t31(s, i); case 32 -> t32(s, i); case 33 -> t33(s, i); case 34 -> t34(s, i); case 35 -> t35(s, i); case 36 -> t36(s, i); case 37 -> t37(s, i); case 38 -> t38(s, i); case 39 -> t39(s, i); default -> 0; }; }
    static void on(String what, MemorySegment s) {
        for (int j = 0; j < NAMES.length; j++) {
            String r;
            try {
                long cold = one(j, s, 5), h = 0;
                for (int i = 0; i < 2000; i++) h = h * 31 + one(j, s, i);
                r = cold + " " + h + (one(j, s, 5) == cold ? "" : " CHANGED");
            } catch (IllegalArgumentException | UnsupportedOperationException e) { r = e.getClass().getSimpleName(); }
            System.out.println(what + " " + NAMES[j] + " " + r);
        }
    }

    static void bulk(MemorySegment a, MemorySegment b) {
        long h = 0;
        for (int r = 0; r < 3000; r++) {
            a.fill((byte) r);
            a.set(JAVA_BYTE, r % 64, (byte) 3);
            MemorySegment.copy(a, 0, b, r % 5, 60);
            h = h * 31 + a.mismatch(b);
            MemorySegment.copy(a, JAVA_INT_UNALIGNED.withOrder(ByteOrder.BIG_ENDIAN), 1, b, JAVA_INT_UNALIGNED, 3, 9);
            h = h * 31 + b.get(JAVA_LONG_UNALIGNED, 3);
            MemorySegment.copy(a, 2, b, 4, 40);
            int[] ints = new int[7];
            MemorySegment.copy(b, JAVA_INT_UNALIGNED, 1, ints, 1, 5);
            MemorySegment.copy(ints, 0, a, JAVA_INT_UNALIGNED, 9, 7);
            h = h * 31 + java.util.Arrays.hashCode(ints) + a.asSlice(8, 40).asByteBuffer().order(ByteOrder.LITTLE_ENDIAN).getInt(3) + a.asReadOnly().toArray(JAVA_BYTE).length;
            h = h * 31 + java.util.Arrays.hashCode(a.asSlice(0, 32).toArray(JAVA_SHORT_UNALIGNED)) + a.elements(MemoryLayout.sequenceLayout(8, JAVA_BYTE).withName("x")).count();
        }
        System.out.println("bulk " + h);
    }
    static void refused(String what, Runnable r) {
        try { r.run(); System.out.println(what + ": done"); }
        catch (Throwable e) { System.out.println(what + ": " + e.getClass().getSimpleName()); }
    }
    public static void main(String[] args) throws Throwable {
        try (Arena a = Arena.ofConfined()) {
            on("native", a.allocate(512, 8));
            on("byte[]", MemorySegment.ofArray(new byte[512]));
            on("char[]", MemorySegment.ofArray(new char[256]));
            on("short[]", MemorySegment.ofArray(new short[256]));
            on("int[]", MemorySegment.ofArray(new int[128]));
            on("long[]", MemorySegment.ofArray(new long[64]));
            on("float[]", MemorySegment.ofArray(new float[128]));
            on("double[]", MemorySegment.ofArray(new double[64]));
            on("direct buffer", MemorySegment.ofBuffer(ByteBuffer.allocateDirect(520).alignedSlice(8)));
            on("heap buffer", MemorySegment.ofBuffer(ByteBuffer.wrap(new byte[512])));
            try (FileChannel f = FileChannel.open(Path.of("mapped"), StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
                on("mapped", f.map(FileChannel.MapMode.READ_WRITE, 0, 512, a));
            }
            bulk(a.allocate(64, 8), a.allocate(64, 8));
            bulk(MemorySegment.ofArray(new byte[64]), MemorySegment.ofArray(new long[8]));
            bulk(a.allocate(64), MemorySegment.ofArray(new byte[64]));
            MemorySegment s = a.allocate(64, 8);
            refused("past the end", () -> s.get(JAVA_INT, 61));
            refused("before", () -> s.get(JAVA_BYTE, -1));
            refused("misaligned", () -> s.get(JAVA_LONG, 4));
            refused("3 GB offset", () -> s.get(JAVA_BYTE, 3L << 30));
            refused("4 GB + 1 offset", () -> s.get(JAVA_BYTE, (1L << 32) + 1));
            refused("3 GB index", () -> s.getAtIndex(JAVA_LONG, 3L << 30));
            refused("index that wraps", () -> s.getAtIndex(JAVA_LONG, 1L << 61));
            refused("3 GB slice", () -> s.asSlice(3L << 30));
            refused("3 GB length", () -> s.asSlice(0, 3L << 30));
            refused("negative allocate", () -> a.allocate(-1));
            refused("read only", () -> s.asReadOnly().set(JAVA_BYTE, 0, (byte) 1));
            refused("copy over the end", () -> MemorySegment.copy(s, 60, s, 0, 8));
            MemorySegment wide = MemorySegment.NULL.reinterpret(Long.MAX_VALUE);
            refused("reinterpreted all of memory, reading what was allocated", () -> { if (wide.get(JAVA_LONG, s.address()) != s.get(JAVA_LONG, 0)) throw new AssertionError(); });
            MemorySegment z = MemorySegment.ofAddress(s.address());
            refused("zero length", () -> z.get(JAVA_BYTE, 0));
            System.out.println("zero length reinterpreted " + z.reinterpret(8).get(JAVA_LONG, 0));
            System.out.println("heap segment address " + MemorySegment.ofArray(new long[2]).asSlice(8).address() + " native " + MemorySegment.ofArray(new long[2]).isNative());
            refused("target layout", () -> { s.set(ADDRESS, 0, s); System.out.println(s.get(ADDRESS.withTargetLayout(MemoryLayout.sequenceLayout(16, JAVA_BYTE)), 0).byteSize()); });
        }
    }
}
