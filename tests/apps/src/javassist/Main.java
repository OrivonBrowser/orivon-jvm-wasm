import javassist.*;
public class Main {
    public static class Base { public int f(int x) { return x; } }
    public static void main(String[] a) throws Exception {
        long t = 0;
        for (int i = 0; i < 100; i++) {
            var pool = ClassPool.getDefault();
            var c = pool.makeClass("Gen" + i, pool.get(Base.class.getName()));
            c.addMethod(CtNewMethod.make("public int f(int x) { int s = 0; for (int k = 0; k < x; k++) s += k * " + (i + 1) + "; return s; }", c));
            var o = (Base) c.toClass(Main.class).getConstructor().newInstance();
            for (int k = 0; k < 300; k++) t += o.f(k);
        }
        System.out.println(t);
    }
}
