/** The three loops of the speed table in notes/docs/java.mdx: each prints the best of ten rounds, in milliseconds. */
public class Speed {
    static int fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }

    static long updates(int[] cells) {
        for (int round = 0; round < 100; round++) for (int i = 0; i < cells.length; i++) cells[i] += i ^ round;
        return cells[12345];
    }

    static long text() {
        StringBuilder all = new StringBuilder();
        long length = 0;
        for (int i = 0; i < 1_000_000; i++) {
            all.append(i).append(',');
            if (all.length() > 100_000) { length += all.length(); all.setLength(0); }
        }
        return length;
    }

    interface Work { long run(); }

    static void best(String name, Work work) {
        long best = Long.MAX_VALUE, answer = 0;
        for (int i = 0; i < 10; i++) {
            long from = System.nanoTime();
            answer = work.run();
            best = Math.min(best, System.nanoTime() - from);
        }
        System.out.printf("%s: %.1f ms (%d)%n", name, best / 1e6, answer);
    }

    public static void main(String[] args) {
        best("fib(30)", () -> fib(30));
        int[] cells = new int[1_000_000];
        best("100 million array updates", () -> updates(cells));
        best("a million numbers as text", Speed::text);
    }
}
