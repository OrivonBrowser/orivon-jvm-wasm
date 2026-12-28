public class StringConcat {
  public static void main(String[] args) {
    int i = -5; long l = 1L << 40; double d = 0.1 + 0.2; float f = 1.0f / 3; char c = 'q'; Object n = null; boolean b = true;
    System.out.println("i=" + i + " l=" + l + " d=" + d + " f=" + f + " c=" + c + " n=" + n + " b=" + b);
    String s = "";
    for (int k = 0; k < 300; k++) s = s + (k % 10);
    System.out.println(s.length() + " " + s.hashCode());
    System.out.println(String.join("|", "a", "b") + " " + "ab".repeat(3) + " " + "  x ".strip() + ".");
    System.out.println(String.format("%08.3f %x %-6s| %,d %+d %o %e", Math.PI, 255, "ab", 1234567, 5, 8, 12345.678));
    System.out.println(Double.MIN_VALUE + " " + Float.MAX_VALUE + " " + Long.MIN_VALUE + " " + (0.0 / 0) + " " + (-1.0 / 0) + " " + 100.0 + " " + 1e22 + " " + 1e-7);
    System.out.println(Integer.toBinaryString(42) + Integer.toHexString(-1) + Long.toString(Long.MAX_VALUE, 36));
    StringBuilder sb = new StringBuilder("stressed").reverse();
    System.out.println(sb.insert(0, '<').append('>').toString());
  }
}
