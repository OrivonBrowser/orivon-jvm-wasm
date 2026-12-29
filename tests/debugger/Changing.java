import java.util.*;

// What jdb.py replaces a class of while it runs, and whose threads, monitors and frames it asks for.
public class Changing {
    static int value(int x) {
        int a = x + 1; // first
        return a;
    }

    static int down(int n) {
        if (n == 0) return value(0);
        return down(n - 1) + 1;
    }

    static long work() {
        long sum = 0;
        for (int i = 0; i < 20_000; i++) sum += value(i) + down(2);
        return sum;
    }

    static String name(int n) { return "n" + n; }

    static int bottom(int n) {
        String text = name(n);
        System.arraycopy(new int[4], 0, new int[4], 0, 4);
        return text.length() + Objects.hash(1, 2) - 994;
    }

    static final Object lock = new Object(), inner = new Object();
    static volatile boolean end;
    static volatile int interrupted;

    static void waits() {
        synchronized (lock) {
            synchronized (inner) {
                while (!end) try { inner.wait(); } catch (InterruptedException e) { interrupted++; }
            }
        }
    }

    static void shown() {
        System.out.println("shown");
    }

    public static void main(String[] args) throws Exception {
        System.out.println(work() + name(1));
        Thread waiting = new Thread(Changing::waits, "waiting");
        waiting.start();
        while (waiting.getState() != Thread.State.WAITING) Thread.sleep(5);
        shown();
        System.out.println(work());
        System.out.println(bottom(12));
        end = true;
        synchronized (inner) { inner.notifyAll(); }
        waiting.join();
        System.out.println("end, interrupted " + interrupted);
    }
}
