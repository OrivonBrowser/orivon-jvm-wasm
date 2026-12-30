import java.lang.reflect.Array;

/** A native method whose parameters hold a double costs what one of ints costs, not a hundred times that. */
public class NativesOfDoubles {
    interface Round { void run(int i); }

    static long best(Round r) {
        long best = Long.MAX_VALUE;
        for (int k = 0; k < 8; k++) {
            long t = System.nanoTime();
            for (int i = 0; i < 4000; i++) r.run(i);
            best = Math.min(best, System.nanoTime() - t);
        }
        return best / 4000;
    }

    public static void main(String[] args) {
        int[] ints = new int[2];
        double[] doubles = new double[2];
        float[] floats = new float[2];
        long i = best(k -> Array.setInt(ints, 0, k)), d = best(k -> Array.setDouble(doubles, 0, k)), f = best(k -> Array.setFloat(floats, 0, k));
        System.err.println("ints " + i + " ns, doubles " + d + " ns, floats " + f + " ns");
        System.out.println("doubles as ints: " + (d < 10 * i + 500));
        System.out.println("floats as ints: " + (f < 10 * i + 500));
        System.out.println(doubles[0] + " " + floats[0] + " " + ints[0]);
    }
}
