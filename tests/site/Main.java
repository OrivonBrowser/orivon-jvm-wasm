import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** An ordinary console program: one command each for what a site's page has to carry. The answers are desktop Java's too. */
public class Main {
    public static void main(String[] args) throws Exception {
        switch (args.length == 0 ? "" : args[0]) {
            case "talk" -> talk();
            case "compute" -> compute(Integer.parseInt(args[1]));
            case "deep" -> deep();
            case "deeper" -> down(0);
            case "fill" -> fill();
            case "fail" -> throw new IllegalStateException("on purpose");
            case "end" -> { System.out.println("ending by itself"); System.exit(Integer.parseInt(args[1])); }
            case "hello" -> System.out.println("hello from Java " + System.getProperty("java.specification.version"));
            default -> { System.err.println("usage: talk | compute <rounds> | deep | deeper | fill | fail | end <code> | hello"); System.exit(64); }
        }
    }

    /** Asks on the terminal until it is told goodbye. */
    static void talk() throws Exception {
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
        System.out.print("What is your name? ");
        System.out.flush();
        String name = in.readLine();
        System.out.println("Hello, " + name + ", " + name.length() + " letters.");
        for (String line; (line = in.readLine()) != null && !line.equals("bye"); ) System.out.println("You said: " + line);
        System.err.println("Goodbye.");
        System.exit(3);
    }

    /** A sieve, a map and a matrix, `rounds` times over: the same sum on every Java, and how long it took on the last line. */
    static void compute(int rounds) {
        long began = System.nanoTime(), sum = 0;
        for (int round = 0; round < rounds; round++) sum += primes(200_000) + words(20_000) + matrix(60);
        System.out.println("sum " + sum);
        System.out.println("took " + (System.nanoTime() - began) / 1_000_000 + " ms");
    }

    static long primes(int below) {
        boolean[] composite = new boolean[below];
        long sum = 0;
        for (int i = 2; i < below; i++) {
            if (composite[i]) continue;
            sum += i;
            for (long j = (long) i * i; j < below; j += i) composite[(int) j] = true;
        }
        return sum;
    }

    static long words(int count) {
        Map<String, Integer> seen = new HashMap<>();
        for (int i = 0; i < count; i++) seen.merge("w" + (i * 7919 % 1009), i, Integer::sum);
        long sum = 0;
        for (var each : seen.entrySet()) sum += each.getKey().hashCode() ^ each.getValue();
        return sum;
    }

    static long matrix(int size) {
        double[][] a = new double[size][size], b = new double[size][size];
        for (int i = 0; i < size; i++) for (int j = 0; j < size; j++) { a[i][j] = i + j; b[i][j] = i - j; }
        double trace = 0;
        for (int i = 0; i < size; i++) for (int j = 0; j < size; j++) for (int k = 0; k < size; k++) if (i == j) trace += a[i][k] * b[k][j];
        return (long) trace;
    }

    static int down(int depth) { return down(depth + 1) + 1; }

    static void deep() {
        for (int time = 1; time <= 3; time++) {
            try { down(0); } catch (StackOverflowError end) { System.out.println("caught " + end); }
        }
        System.out.println("and goes on");
    }

    static void fill() {
        List<byte[]> held = new ArrayList<>();
        try { while (true) held.add(new byte[1 << 20]); } catch (OutOfMemoryError end) { held.clear(); System.out.println("caught " + end); }
    }
}
