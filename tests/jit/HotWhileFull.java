// needs: quiet
// release: 27
// vm: -Xmx128m
import java.lang.classfile.ClassFile;
import java.lang.classfile.Label;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import java.util.function.IntUnaryOperator;
import static java.lang.constant.ConstantDescs.CD_int;

/**
 * Methods get hot in a program that has little memory left: all it may have is taken but one piece, of 2 MB, then 1, then half of one. The compiler of
 * hot methods needs memory for each, and more for a large one: where there is too little the method goes on in the interpreter, nothing ends and no
 * answer changes. Two threads come late to what others have compiled, which they take many methods at a time. Then the memory is given back.
 * A computer has more than a test may take, so on desktop Java nothing is taken.
 */
public class HotWhileFull {
    static final int MB = 1 << 20, METHODS = 48, STEPS = 780;
    static final boolean PAGE = System.getProperty("os.arch").startsWith("wasm");
    static sun.misc.Unsafe memory;

    /** All that can be had but one piece of `left` bytes. */
    static List<Long> take(long left) {
        List<Long> taken = new ArrayList<>(4096);
        long hole = memory.allocateMemory(left);
        for (int size = 256 * MB; size >= 64 << 10; size /= 2) {
            try { for (;;) taken.add(memory.allocateMemory(size)); } catch (OutOfMemoryError e) { }
        }
        memory.freeMemory(hole);
        return taken;
    }

    /** METHODS methods, each a line of STEPS steps of ten bytes: near the 8,000 bytes that are the most the compiler takes. */
    static List<IntUnaryOperator> large() throws Throwable {
        List<IntUnaryOperator> all = new ArrayList<>();
        for (int m = 0; m < METHODS; m++) {
            int number = m;
            byte[] bytes = ClassFile.of().build(ClassDesc.of("Large"), c -> c.withInterfaceSymbols(ClassDesc.of("java.util.function.IntUnaryOperator"))
                .withMethodBody("<init>", ConstantDescs.MTD_void, ClassFile.ACC_PUBLIC, code ->
                    code.aload(0).invokespecial(ConstantDescs.CD_Object, "<init>", ConstantDescs.MTD_void).return_())
                .withMethodBody("applyAsInt", MethodTypeDesc.of(CD_int, CD_int), ClassFile.ACC_PUBLIC, code -> {
                    for (int s = 0; s < STEPS; s++) {
                        Label over = code.newLabel();
                        code.iload(1).bipush(s % 100 + 1).imul().sipush(number * 600 + s).ixor().istore(1);
                        if (s % 60 == 0) code.iload(1).ifne(over).iinc(1, 7).labelBinding(over);
                    }
                    code.iload(1).ireturn();
                }));
            all.add((IntUnaryOperator) MethodHandles.lookup().defineHiddenClass(bytes, true).lookupClass().getConstructor().newInstance());
        }
        return all;
    }

    static int run(List<IntUnaryOperator> methods, int times) {
        int sum = 0;
        for (IntUnaryOperator m : methods) for (int i = 0; i < times; i++) sum = sum * 31 + m.applyAsInt(i);
        return sum;
    }

    public static void main(String[] args) throws Throwable {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        memory = (sun.misc.Unsafe) field.get(null);
        List<IntUnaryOperator> methods = large();
        int times = Integer.getInteger("times", 600);
        System.out.println("cold " + run(methods, 2));
        int[] late = new int[2];
        Object gate = new Object();
        boolean[] open = {false};
        Thread[] threads = new Thread[2];
        for (int i = 0; i < 2; i++) {
            int n = i;
            threads[i] = new Thread(() -> {
                run(methods, 1);
                synchronized (gate) { while (!open[0]) try { gate.wait(); } catch (InterruptedException e) { } }
                late[n] = run(methods, times);
            });
            threads[i].start();
        }
        for (long left = Integer.getInteger("left", 2048) * 1024L, round = 0; round < 3; left /= 2, round++) {
            List<Long> taken = PAGE ? take(left) : List.of();
            try {
                System.out.println("with little left " + run(methods.subList((int) round * METHODS / 4, (int) (round + 1) * METHODS / 4), times));
                if (round == 2) {
                    synchronized (gate) { open[0] = true; gate.notifyAll(); }
                    for (Thread t : threads) t.join();
                }
            } finally { for (long block : taken) memory.freeMemory(block); }
        }
        System.out.println("late " + late[0] + " " + late[1]);
        System.out.println("with all again " + run(methods, times));
    }
}
