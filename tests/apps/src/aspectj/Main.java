public class Main {
    static int fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }
    static String greet(String n) { return "hi " + n; }
    public static void main(String[] a) {
        long t0 = System.nanoTime();
        long s = 0; for (int i = 0; i < 30; i++) s += fib(22);
        System.out.println(s + " " + greet("x"));
        System.err.println("work " + (System.nanoTime() - t0) / 1000000 + " ms");
    }
}
