import java.util.*;

// What jdb.py steps through. The numbers of its lines are in the commands there.
public class Debuggee {
    static int count;
    int field = 3;

    static int twice(int x) {
        int y = x * 2;
        count++;
        return y;
    }

    void change(String text) {
        field += text.length();
        Object[] array = {1, "two", null, 4.0};
        System.out.println("changed " + field + " " + array.length);
    }

    static void fail() {
        try {
            throw new IllegalStateException("on purpose");
        } catch (IllegalStateException e) {
            System.out.println("caught " + e.getMessage());
        }
    }

    public static void main(String[] args) throws Exception {
        long sum = 0;
        for (int i = 0; i < 30_000; i++) sum += twice(i);
        System.out.println("sum " + sum);
        Debuggee d = new Debuggee();
        d.change("hello");
        Thread other = new Thread(() -> System.out.println("other " + twice(21)), "other");
        other.start();
        other.join();
        fail();
        System.out.println("end " + count);
    }
}
