// jars: jna-5.16.0.jar
// native: libjnidispatch.so
// vm: -Djna.nosys=false
// timeout: 180
import com.sun.jna.*;
import com.sun.jna.ptr.*;
import java.util.*;

/** JNA by its own library: functions of the C library by an interface and by direct mapping, callbacks, structures, and more calls than an engine has stacks for. */
public class Jna {
    public interface C extends Library {
        C INSTANCE = Native.load("c", C.class);
        int abs(int i);
        double atof(String text);
        String strstr(String text, String part);
        NativeLong strlen(String text);
        int sprintf(byte[] into, String format, Object... values);
        interface Compare extends Callback { int invoke(Pointer a, Pointer b); }
        void qsort(Pointer base, SizeT count, SizeT size, Compare compare);
        int gettimeofday(Pointer into, Pointer zone);
        Div div(int a, int b);
    }
    public static class SizeT extends IntegerType { public SizeT() { this(0); } public SizeT(long value) { super(Native.SIZE_T_SIZE, value, true); } }
    @Structure.FieldOrder({ "quot", "rem" }) public static class Div extends Structure implements Structure.ByValue { public int quot, rem; }
    @Structure.FieldOrder({ "flag", "value", "text", "in" }) public static class Mixed extends Structure {
        public byte flag; public double value; public String text; public int[] in = new int[3];
        public Mixed() { super(ALIGN_MSVC); }
    }
    public static class Direct { static { Native.register("m"); } static native double cos(double x); static native double pow(double x, double y); }

    public static void main(String[] args) {
        System.out.println(C.INSTANCE.abs(-42) + " " + C.INSTANCE.atof("2.75") + " " + C.INSTANCE.strstr("a needle here", "needle") + " " + C.INSTANCE.strlen("four"));
        byte[] into = new byte[64];
        System.out.println(C.INSTANCE.sprintf(into, "%d %.3f %s", 7, 0.125, "text") + " " + Native.toString(into));
        Div div = C.INSTANCE.div(17, 5);
        System.out.println(div.quot + " " + div.rem);
        Memory numbers = new Memory(4 * 200);
        int[] calls = { 0 };
        for (int i = 0; i < 200; i++) numbers.setInt(4L * i, i * 7919 % 211);
        C.INSTANCE.qsort(numbers, new SizeT(200), new SizeT(4), (a, b) -> { calls[0]++; return Integer.compare(a.getInt(0), b.getInt(0)); });
        int[] sorted = numbers.getIntArray(0, 200);
        for (int i = 1; i < 200; i++) if (sorted[i - 1] > sorted[i]) throw new AssertionError();
        System.out.println("sorted " + (calls[0] > 200));
        Mixed m = new Mixed(); m.flag = 1; m.value = 6.5; m.text = "inside"; m.in[2] = 9; m.write();
        Mixed read = new Mixed();
        byte[] raw = m.getPointer().getByteArray(0, m.size());
        read.getPointer().write(0, raw, 0, raw.length); read.read();
        System.out.println(read.flag + " " + read.value + " " + read.text + " " + Arrays.toString(read.in) + " value at " + m.getPointer().getDouble(8));
        double sum = 0;
        for (int i = 0; i < 60_000; i++) sum += Direct.cos(i) * Direct.pow(1.00001, i);
        System.out.println(Math.round(sum * 1e6));
        long all = 0;
        for (int i = 0; i < 40_000; i++) all += C.INSTANCE.abs(-i);
        System.out.println(all);
    }
}
