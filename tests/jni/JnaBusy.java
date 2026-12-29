// jars: jna-5.16.0.jar
// native: libjnidispatch.so
// vm: -Djna.nosys=false
// timeout: 60
// exit: 2
import com.sun.jna.*;

/** JNA beside a thread that computes: its library looks functions up and makes callbacks by itself, not through the virtual machine. */
public class JnaBusy {
    public interface C extends Library {
        interface Compare extends Callback { int invoke(Pointer a, Pointer b); }
        void qsort(Pointer base, NativeLong count, NativeLong size, Compare compare);
        int atoi(String s); int abs(int i); int toupper(int c); int isdigit(int c); NativeLong strlen(String s);
    }
    static volatile boolean busy;
    public static void main(String[] args) {
        Thread t = new Thread(() -> { int i = 0; while (true) { i++; busy = true; } }); t.setDaemon(true); t.start();
        while (!busy) Thread.onSpinWait();
        long b = System.nanoTime();
        C c = Native.load("c", C.class);
        System.out.println("looked up " + c.atoi("12") + " " + c.abs(-3) + " " + (char) c.toupper('a') + " " + (c.isdigit('5') != 0) + " " + c.strlen("four"));
        System.err.println("time look-ups " + (System.nanoTime() - b) / 1_000_000 + " ms"); b = System.nanoTime();
        for (int round = 0; round < 10; round++) {
            Memory m = new Memory(20); for (int i = 0; i < 5; i++) m.setInt(4 * i, i * 3 % 5);
            c.qsort(m, new NativeLong(5), new NativeLong(4), new C.Compare() { public int invoke(Pointer x, Pointer y) { return Integer.compare(x.getInt(0), y.getInt(0)); } });
            for (int i = 0; i < 5; i++) if (m.getInt(4 * i) != i) throw new AssertionError();
        }
        System.err.println("time callbacks " + (System.nanoTime() - b) / 1_000_000 + " ms");
        System.out.println("10 callbacks made and called");
        System.exit(2);
    }
}
