public class Main {
    public static void main(String[] a) throws Exception {
        bsh.Interpreter in = new bsh.Interpreter();
        in.eval("int fib(int n) { if (n < 2) return n; return fib(n-1) + fib(n-2); }");
        System.out.println(in.eval("fib(20)"));
        System.out.println(in.eval("m = new java.util.TreeMap(); for (i = 0; i < 3000; i++) { k = i % 13; m.put(k, (m.get(k) == null ? 0 : m.get(k)) + i); } m.toString()"));
        System.out.println(in.eval("r = new Runnable() { run() { print(\"ran\"); } }; r.run(); 1"));
    }
}
