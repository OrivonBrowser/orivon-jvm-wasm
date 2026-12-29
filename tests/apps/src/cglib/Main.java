import net.sf.cglib.proxy.*;
public class Main {
    public static class S { public long f(long x) { return x + 1; } public String g() { return "g"; } }
    public static void main(String[] a) {
        var e = new Enhancer(); e.setSuperclass(S.class);
        int[] calls = {0};
        e.setCallback((MethodInterceptor) (obj, m, args, proxy) -> { calls[0]++; var r = proxy.invokeSuper(obj, args); return r instanceof Long l ? l * 2 : r; });
        var s = (S) e.create();
        long t = 0; for (int i = 0; i < 200000; i++) t += s.f(i);
        System.out.println(t + " " + calls[0] + " " + s.g() + " " + (s.getClass().getSuperclass() == S.class));
    }
}
