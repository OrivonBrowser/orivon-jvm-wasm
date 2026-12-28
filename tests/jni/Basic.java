// native: libbasic.so basic.c
import java.nio.ByteBuffer;
import java.util.function.IntBinaryOperator;

/** A library in C: numbers, strings, arrays, direct buffers, exceptions, calls back into Java and threads of its own. */
public class Basic {
    static native int add(int a, int b);
    static native long wide(long a, double b, float c, short d, byte e, char f, boolean g);
    static native String greet(String who);
    static native long sum(int[] values);
    static native void reverse(byte[] bytes);
    static native void fill(ByteBuffer direct);
    static native ByteBuffer wrap();
    static native void fail(String why);
    static native int callback(IntBinaryOperator op, int times);
    static native int threads(int count, Basic target);
    static native int registered(int x);

    final java.util.concurrent.atomic.AtomicInteger seen = new java.util.concurrent.atomic.AtomicInteger();
    void ping(int n) { seen.addAndGet(n); }

    public static void main(String[] args) {
        System.loadLibrary("basic");
        System.out.println("add " + add(2, 40));
        System.out.println("wide " + wide(1L << 40, 2.5, 1.5f, (short) -3, (byte) -4, 'A', true));
        System.out.println(greet("caf\u00e9 \u4e16"));
        int[] v = new int[100_000];
        for (int i = 0; i < v.length; i++) v[i] = i;
        System.out.println("sum " + sum(v));
        byte[] b = {1, 2, 3, 4, 5};
        reverse(b);
        System.out.println(java.util.Arrays.toString(b));
        ByteBuffer d = ByteBuffer.allocateDirect(8);
        fill(d);
        System.out.println("buffer " + d.get(0) + " " + d.get(7));
        ByteBuffer w = wrap();
        System.out.println("wrapped " + w.capacity() + " " + (char) w.get(0));
        try { fail("on purpose"); } catch (IllegalStateException e) { System.out.println("caught " + e.getMessage()); }
        System.out.println("callback " + callback((x, y) -> x * 31 + y, 1000));
        try { callback((x, y) -> { throw new ArithmeticException("from java"); }, 1); }
        catch (ArithmeticException e) { System.out.println("caught " + e.getMessage()); }
        Basic t = new Basic();
        System.out.println("threads " + threads(8, t) + " " + t.seen.get());
        int hot = 0;
        for (int i = 0; i < 300_000; i++) hot += add(i, registered(i));
        System.out.println("hot " + hot);
    }
}
