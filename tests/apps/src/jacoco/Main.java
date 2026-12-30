public class Main {
    static int fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }
    static String greet(String n) { return "hi " + n; }
    public static void main(String[] a) throws Exception {
        long t0 = System.nanoTime();
        long s = 0; for (int i = 0; i < 30; i++) s += fib(22);
        System.out.println(s + " " + greet("x"));
        var agent = org.jacoco.agent.rt.RT.getAgent();
        var data = agent.getExecutionData(false);
        var store = new org.jacoco.core.data.ExecutionDataStore();
        var r = new org.jacoco.core.data.ExecutionDataReader(new java.io.ByteArrayInputStream(data));
        r.setExecutionDataVisitor(store); r.setSessionInfoVisitor(i -> {}); r.read();
        var b = new org.jacoco.core.analysis.CoverageBuilder();
        try (var in = Main.class.getResourceAsStream("Main.class")) { new org.jacoco.core.analysis.Analyzer(store, b).analyzeClass(in, "Main"); }
        for (var c : b.getClasses()) System.out.println(c.getName() + " " + c.getInstructionCounter().getCoveredCount() + "/" + c.getInstructionCounter().getTotalCount());
        System.err.println("work " + (System.nanoTime() - t0) / 1000000 + " ms");
    }
}
