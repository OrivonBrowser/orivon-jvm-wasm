// Java and C calling each other ten deep, with a long, a double, a float and an object, thousands of times over.
// native: libpingpong.so pingpong.c
// vm: -Xss4m
public class JniPingPong {
    static native int down(int n);
    static native long downArgs(int n, long a, double b, float c, Object o);
    static int javaDown(int n) { return n == 0 ? 0 : down(n - 1) + 1; }
    static long javaDownArgs(int n, long a, double b, float c, Object o) {
        return n == 0 ? a + (long) b + (long) c + o.hashCode() : downArgs(n - 1, a * 3 + n, b + 0.5, c + 1, o) + 1;
    }
    public static void main(String[] args) {
        System.loadLibrary("pingpong");
        long t0 = System.currentTimeMillis();
        String what = args.length > 0 ? args[0] : "both";
        for (int r = 1; r <= 3000; r++) {
            if (!what.equals("args") && javaDown(20) != 20) throw new AssertionError();
            if (!what.equals("down") && downArgs(10, r, 1, 2, "s") != downArgs(10, r, 1, 2, "s")) throw new AssertionError();
            if (r <= 10 || r % 500 == 0) { System.out.println(r); System.out.flush(); }
        }
        System.out.println(javaDown(1000)); System.out.flush();
        System.out.println(downArgs(1000, 1, 2.5, 3, "seed"));
    }
}
