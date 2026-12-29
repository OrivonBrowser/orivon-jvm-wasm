// A program that calls C very often through java.lang.foreign, down and up, from two threads, and allocates nothing else: each call has to give back what it took.
// native: libmany.so many.c
// release: 25
// timeout: 200
import java.lang.foreign.*;
import java.lang.invoke.*;
import static java.lang.foreign.ValueLayout.*;

public class ManyCalls {
    public static double half(double x) { return x / 2; }
    static long many(int n) throws Throwable {
        Linker l = Linker.nativeLinker();
        MethodHandle labs = l.downcallHandle(l.defaultLookup().find("abs").orElseThrow(), FunctionDescriptor.of(JAVA_INT, JAVA_INT));
        MethodHandle through = l.downcallHandle(SymbolLookup.loaderLookup().find("through").orElseThrow(), FunctionDescriptor.of(JAVA_DOUBLE, ADDRESS, JAVA_FLOAT, JAVA_LONG));
        long sum = 0;
        try (Arena a = Arena.ofConfined()) {
            MemorySegment half = l.upcallStub(MethodHandles.lookup().findStatic(ManyCalls.class, "half", MethodType.methodType(double.class, double.class)), FunctionDescriptor.of(JAVA_DOUBLE, JAVA_DOUBLE), a);
            for (int i = 0; i < n; i++) sum += (int) labs.invokeExact(-i);
            for (int i = 0; i < n / 4; i++) sum += (long) (double) through.invokeExact(half, i * 2f, (long) i);
        }
        return sum;
    }
    public static void main(String[] args) throws Throwable {
        System.loadLibrary("many");
        System.out.println("main " + many(200_000));
        Thread t = new Thread(() -> { try { System.out.println("thread " + many(60_000)); } catch (Throwable e) { e.printStackTrace(System.out); } });
        t.start(); t.join();
    }
}
