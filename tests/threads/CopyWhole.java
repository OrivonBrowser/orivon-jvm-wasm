// release: 17
// timeout: 120
// System.arraycopy from one array to another while a second thread reads the target: an element is read as it was before or as it is after, never with bytes of both, for
// every size of element, at any place in the array and for copies of every length, also where source and target are one array.
public class CopyWhole {
  static final int N = 5000;
  static volatile boolean stop;
  static volatile int passes;
  static final short[] s = new short[N], s0 = new short[N], s1 = new short[N];
  static final char[] c = new char[N], c0 = new char[N], c1 = new char[N];
  static final int[] i = new int[N], i0 = new int[N], i1 = new int[N];
  static final float[] f = new float[N], f0 = new float[N], f1 = new float[N];
  static final long[] l = new long[N], l0 = new long[N], l1 = new long[N];
  static final double[] d = new double[N], d0 = new double[N], d1 = new double[N];
  static long torn, looked;

  static void look(int k) {
    int a = s[k] & 0xffff; if (a != 0 && a != 0xffff) torn++;
    int b = c[k]; if (b != 0 && b != 0xffff) torn++;
    int x = i[k]; if (x != 0 && x != -1) torn++;
    int y = Float.floatToRawIntBits(f[k]); if (y != 0 && y != -1) torn++;
    long z = l[k]; if (z != 0 && z != -1L) torn++;
    long w = Double.doubleToRawLongBits(d[k]); if (w != 0 && w != -1L) torn++;
    looked++;
  }

  static void copy(Object a, Object b, Object to, int from, int at, int length, int round) {
    System.arraycopy((round & 1) == 0 ? a : b, from, to, at, length);
    // One array, moved over itself up and down.
    System.arraycopy(to, at, to, at + 1, length - 1);
    System.arraycopy(to, at + 1, to, at, length - 1);
  }

  public static void main(String[] args) throws Exception {
    java.util.Arrays.fill(s1, (short) -1); java.util.Arrays.fill(c1, (char) 0xffff); java.util.Arrays.fill(i1, -1);
    java.util.Arrays.fill(f1, Float.intBitsToFloat(-1)); java.util.Arrays.fill(l1, -1L); java.util.Arrays.fill(d1, Double.longBitsToDouble(-1L));
    Thread reader = new Thread(() -> { while (!stop) { for (int k = 0; k < N; k++) look(k); passes = passes + 1; } });
    reader.start();
    int[] lengths = { 2, 7, 63, 257, 1025, 2049, 4097, 4900 };
    // The reader is at work before the copies begin.
    while (passes == 0) Thread.sleep(1);
    for (int round = 0; round < 6000; round++) {
      int length = lengths[(round >> 1) % lengths.length], from = round % 17, at = (round >> 3) % 13;
      copy(s0, s1, s, from, at, length, round); copy(c0, c1, c, from, at, length, round); copy(i0, i1, i, from, at, length, round);
      copy(f0, f1, f, from, at, length, round); copy(l0, l1, l, from, at, length, round); copy(d0, d1, d, from, at, length, round);
    }
    while (passes < 3) Thread.sleep(1);
    stop = true; reader.join();
    System.out.println("torn " + torn);
    System.out.println("looked " + (looked > 0));
  }
}
