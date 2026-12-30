// Functions of C of types not called before, called for the first time while another thread computes and never waits.
// release: 25
// vm: --enable-native-access=ALL-UNNAMED
// timeout: 30
import java.lang.foreign.*;
import java.lang.invoke.*;
import static java.lang.foreign.ValueLayout.*;

public class NewTypeWhileBusy {
    static volatile boolean stop, busy;
    static final Linker L = Linker.nativeLinker();
    static MethodHandle down(String name, MemoryLayout result, MemoryLayout... given) { return L.downcallHandle(L.defaultLookup().find(name).orElseThrow(), FunctionDescriptor.of(result, given)); }
    public static void main(String[] args) throws Throwable {
        MethodHandle abs = down("abs", JAVA_INT, JAVA_INT), sqrt = down("sqrt", JAVA_DOUBLE, JAVA_DOUBLE), fma = down("fma", JAVA_DOUBLE, JAVA_DOUBLE, JAVA_DOUBLE, JAVA_DOUBLE), powf = down("powf", JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT);
        System.out.println("nobody busy " + (int) abs.invokeExact(-3));
        Thread t = new Thread(() -> { long k = 1; busy = true; while (!stop) k = k * 31 + 7; });
        t.setDaemon(true); t.start();
        while (!busy) Thread.onSpinWait();
        Thread.sleep(300);
        System.out.println("sqrt " + (double) sqrt.invokeExact(16.0));
        System.out.println("fma " + (double) fma.invokeExact(2.0, 3.0, 4.0));
        System.out.println("powf " + (float) powf.invokeExact(2f, 5f));
        stop = true; t.join();
        System.out.println("ended");
    }
}
