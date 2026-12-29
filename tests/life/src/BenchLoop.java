import java.util.*;

/** tests/bench's programs again and again for hours: a line for each round, with the time of each program and whether its answer is still the first. */
public class BenchLoop {
    public static void main(String[] a) throws Throwable {
        long end = System.nanoTime() + Long.parseLong(a[0]) * 60_000_000_000L; String not = a.length > 1 ? a[1] : "";
        Programs.register(); Map<String, Long> sums = new HashMap<>(); int wrong = 0;
        for (int round = 1; System.nanoTime() < end; round++) {
            StringBuilder line = new StringBuilder(); long all = System.nanoTime();
            for (Bench.Work w : Bench.ALL) {
                if (!not.isEmpty() && w.name().matches(not)) continue;
                long t = System.nanoTime(), sum = 0; int n = 0;
                do { sum = w.run().applyAsLong(w.units()); n++; } while (System.nanoTime() - t < 500_000_000);
                line.append(' ').append(w.name()).append('=').append((System.nanoTime() - t) / n / 100_000 / 10.0);
                Long was = sums.putIfAbsent(w.name(), sum); if (was != null && was != sum) { wrong++; line.append("(WRONG)"); }
            }
            System.out.println("round " + round + " | " + (System.nanoTime() - all) / 1_000_000 + " ms | wrong " + wrong + " | heap " + ((Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20) + " |" + line);
        }
        for (var e : new TreeMap<>(sums).entrySet()) System.out.println("BENCH " + e.getKey() + " " + Long.toHexString(e.getValue()));
        System.out.println("over, wrong " + wrong); System.exit(0);
    }
}
