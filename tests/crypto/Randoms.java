// timeout: 90
import java.security.*;
import java.util.*;
import java.util.random.RandomGenerator;

public class Randoms {
  public static void main(String[] args) throws Exception {
    SecureRandom r = new SecureRandom(); byte[] a = new byte[1 << 20], b = new byte[1 << 20]; r.nextBytes(a); r.nextBytes(b); System.out.println(!Arrays.equals(a, b));
    int ones = 0; for (byte x : a) ones += Integer.bitCount(x & 255); System.out.println(Math.abs(ones - (4 << 20)) < 100000);
    System.out.println(SecureRandom.getInstanceStrong().generateSeed(16).length);
    System.out.println(SecureRandom.getInstance("DRBG").nextInt(10) < 10);
    System.out.println(UUID.randomUUID().version() + " " + !UUID.randomUUID().equals(UUID.randomUUID()) + " " + UUID.nameUUIDFromBytes(new byte[] {1}));
    System.out.println(RandomGenerator.of("L64X128MixRandom").nextInt(1) + " " + new SplittableRandom(42).nextLong() + " " + new Random(42).nextInt(1000));
  }
}
