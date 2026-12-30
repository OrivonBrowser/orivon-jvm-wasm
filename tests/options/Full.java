import java.util.*;

// Runs out of the memory of -Xmx, for the options that say what happens then.
public class Full {
    public static void main(String[] args) {
        List<Object> kept = new ArrayList<>();
        try {
            while (true) kept.add(new long[10_000]);
        } catch (OutOfMemoryError e) {
            kept = null;
            System.out.println("@= " + e);
        }
        System.out.println("= end");
    }
}
