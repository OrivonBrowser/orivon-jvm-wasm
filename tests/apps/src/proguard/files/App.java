import java.util.*;
public class App {
    interface Op { int f(int x); }
    static class Dbl implements Op { public int f(int x) { return 2 * x; } }
    static class Inc implements Op { public int f(int x) { return x + 1; } }
    static class Never { String big() { return "never"; } }
    static void unused() { new Never().big(); }
    public static void main(String[] args) {
        Op[] ops = { new Dbl(), new Inc() };
        int v = 1; for (int i = 0; i < 30; i++) v = ops[i % 2].f(v) % 100003;
        System.out.println("app says " + v + " " + new TreeSet<>(List.of("c", "a", "b")));
    }
}
