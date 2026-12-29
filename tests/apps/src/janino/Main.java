import org.codehaus.janino.*;
public class Main {
    public static void main(String[] a) throws Exception {
        for (int k = 0; k < 40; k++) {
            ExpressionEvaluator ee = new ExpressionEvaluator();
            ee.setParameters(new String[] {"x"}, new Class[] {int.class});
            ee.cook("x * x + " + k);
            if (k % 10 == 0) System.out.println(ee.evaluate(new Object[] {k + 3}));
        }
        SimpleCompiler sc = new SimpleCompiler();
        sc.cook("public class Sum implements java.util.function.IntUnaryOperator { public int applyAsInt(int n) { int s = 0; for (int i = 0; i < n; i++) { s = s * 31 + i; } return s; } }");
        var op = (java.util.function.IntUnaryOperator) sc.getClassLoader().loadClass("Sum").getConstructor().newInstance();
        long t = 0;
        for (int i = 0; i < 3000; i++) t += op.applyAsInt(i);
        System.out.println(t);
    }
}
