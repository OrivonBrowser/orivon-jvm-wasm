// timeout: 300
import java.util.SplittableRandom;

/** Math.fma rounds once: every three of 56 edge values and ten million others, for float and for double, each block told by a hash. */
public class Fma {
    static long hash;
    static void add(long bits) { hash = (hash ^ bits) * 0x9E3779B97F4A7C15L; hash ^= hash >>> 29; }
    static void say(String what) { System.out.println(what + " " + Long.toHexString(hash)); hash = 0; }
    static double[] doubles = { 0.0, 1, 2, 3, 0.5, 0.1, 1 + 0x1p-52, 1 - 0x1p-53, 1 + 0x1p-27, 1 - 0x1p-27, 0x1p53, 0x1p53 + 2, 0x1p-53, 0x1p-54, Double.MAX_VALUE, Double.MIN_VALUE,
        Double.MIN_NORMAL, Double.MIN_NORMAL - Double.MIN_VALUE, Double.POSITIVE_INFINITY, 0x1p1000, 0x1p-1000, 0x1p-537, 0x1p-538, 0x1.8p-537, 0x1.fffffffffffffp1022, 1e16, 134217729, 0x1.0000002p-540 };
    static float[] floats = { 0f, 1, 2, 3, 0.5f, 0.1f, 1 + 0x1p-23f, 1 - 0x1p-24f, 1 + 0x1p-12f, 1 - 0x1p-12f, 0x1p24f, 0x1p24f + 2, 0x1p-24f, 0x1p-25f, Float.MAX_VALUE, Float.MIN_VALUE,
        Float.MIN_NORMAL, Float.MIN_NORMAL - Float.MIN_VALUE, Float.POSITIVE_INFINITY, 0x1p120f, 0x1p-120f, 0x1p-74f, 0x1p-75f, 0x1.8p-74f, 0x1.fffffep126f, 16777217, 4097, 0x1.002p-75f };

    static void edges() {
        for (int a = 0; a < 2 * doubles.length; a++) for (int b = 0; b < 2 * doubles.length; b++) for (int c = 0; c < 2 * doubles.length; c++) add(Double.doubleToLongBits(Math.fma(one(a), one(b), one(c))));
        say("double edges");
        for (int a = 0; a < 2 * floats.length; a++) for (int b = 0; b < 2 * floats.length; b++) for (int c = 0; c < 2 * floats.length; c++) add(Float.floatToIntBits(Math.fma(two(a), two(b), two(c))));
        say("float edges");
        double n = Double.NaN;
        System.out.println(Math.fma(n, 1, 1) + " " + Math.fma(1, n, 1) + " " + Math.fma(1, 1, n) + " " + Math.fma(0.0, 1 / 0.0, 1) + " " + Math.fma(1 / 0.0, 1, -1 / 0.0) + " " + Math.fma(-0.0, 1, -0.0) + " " + Math.fma(Float.NaN, 1f, 1f));
    }
    static double one(int i) { return i < doubles.length ? doubles[i] : -doubles[i - doubles.length]; }
    static float two(int i) { return i < floats.length ? floats[i] : -floats[i - floats.length]; }

    // c is near -a * b, or a half of a unit of it away, in every second: there the one rounding shows.
    static void someDoubles(SplittableRandom r, int n) {
        for (int i = 0; i < n; i++) {
            double a = Double.longBitsToDouble(r.nextLong()), b = Double.longBitsToDouble(r.nextLong()), c;
            switch (i & 7) {
                case 0: c = Double.longBitsToDouble(r.nextLong()); break;
                case 1: a = 1 + r.nextDouble(); b = 1 + r.nextDouble(); c = -a * b; break;
                case 2: a = 1 + r.nextDouble(); b = 1 + r.nextDouble(); c = Math.scalb(r.nextDouble() - 0.5, r.nextInt(120) - 60); break;
                case 3: a = 1 + r.nextInt(1 << 26) * 0x1p-26; b = 1 + r.nextInt(1 << 26) * 0x1p-26; c = Math.scalb(1.0, 53 - r.nextInt(108)); break;
                case 4: b = Math.scalb(1 / a, r.nextInt(9) - 1074); c = Math.scalb(r.nextDouble(), -1022 - r.nextInt(40)); break;
                case 5: b = Math.scalb(1 + r.nextDouble(), Math.max(-1022, Math.min(1023, 1022 - Math.getExponent(a)))); c = -Double.MAX_VALUE * r.nextDouble(); break;
                case 6: a = r.nextLong(1L << 53); b = r.nextInt(1 << 20); c = r.nextLong(1L << 53) * 0.5; break;
                default: c = -a * b; c += Math.ulp(c) * (r.nextInt(5) - 2) / 2;
            }
            add(Double.doubleToLongBits(Math.fma(a, b, c)));
        }
    }
    static void someFloats(SplittableRandom r, int n) {
        for (int i = 0; i < n; i++) {
            float a = Float.intBitsToFloat(r.nextInt()), b = Float.intBitsToFloat(r.nextInt()), c;
            switch (i & 7) {
                case 0: c = Float.intBitsToFloat(r.nextInt()); break;
                case 1: a = 1 + (r.nextInt(1 << 23)) * 0x1p-23f; b = 1 + (r.nextInt(1 << 23)) * 0x1p-23f; c = -a * b; break;
                case 2: a = 1 + (r.nextInt(1 << 23)) * 0x1p-23f; b = 1 + (r.nextInt(1 << 23)) * 0x1p-23f; c = Math.scalb((float) r.nextDouble() - 0.5f, r.nextInt(80) - 40); break;
                case 3: a = 1 + r.nextInt(1 << 12) * 0x1p-12f; b = 1 + r.nextInt(1 << 12) * 0x1p-12f; c = Math.scalb(1f, 40 - r.nextInt(80)); break;
                case 4: b = Math.scalb(1 / a, r.nextInt(9) - 149); c = Math.scalb((float) r.nextDouble(), -126 - r.nextInt(20)); break;
                case 5: b = Math.scalb(1 + (float) r.nextDouble(), Math.max(-126, Math.min(127, 126 - Math.getExponent(a)))); c = -Float.MAX_VALUE * (float) r.nextDouble(); break;
                case 6: a = r.nextInt(1 << 24); b = r.nextInt(1 << 24); c = Math.scalb(1f, r.nextInt(60) - 30); break;
                default: c = -a * b; c += Math.ulp(c) * (r.nextInt(5) - 2) / 2;
            }
            add(Float.floatToIntBits(Math.fma(a, b, c)));
        }
    }
    public static void main(String[] args) {
        edges();
        SplittableRandom r = new SplittableRandom(20261229);
        for (int block = 0; block < 10; block++) { someDoubles(r, 1_000_000); say("doubles " + block); someFloats(r, 1_000_000); say("floats " + block); }
        edges();
        long t = System.nanoTime(); double d = 1; for (int i = 0; i < 2_000_000; i++) d = Math.fma(d, 0.999, i);
        System.err.println("time of one fma " + (System.nanoTime() - t) / 2_000_000.0 + " ns " + d);
        System.out.println(Math.round(d));
    }
}
