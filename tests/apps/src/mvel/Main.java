public class Main {
    public static void main(String[] a) {
        var vars = new java.util.HashMap<String, Object>();
        vars.put("n", 2000);
        System.out.println(org.mvel2.MVEL.eval("s = 0; for (i = 0; i < n; i++) { s += i % 7 }; s", vars));
        var c = org.mvel2.MVEL.compileExpression("x * y + 1");
        long t = 0;
        for (int i = 0; i < 20000; i++) t += ((Number) org.mvel2.MVEL.executeExpression(c, java.util.Map.of("x", i, "y", 3))).longValue();
        System.out.println(t);
    }
}
