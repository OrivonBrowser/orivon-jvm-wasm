// jars: snappy-java-1.1.10.8.jar
// native: libsnappyjava.so
import org.xerial.snappy.BitShuffle;
import org.xerial.snappy.SnappyInputStream;
import org.xerial.snappy.SnappyOutputStream;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Random;

/** snappy-java with its own library: arrays, direct buffers, streams and bitshuffle. */
public class Snappy {
    public static void main(String[] args) throws Exception {
        // The jar looks for its library only among its own resources, which have none for this processor. Where the
        // site ships one in java.library.path, this is snappy-java's switch for loading it from there.
        if (new File(System.getProperty("app"), "libsnappyjava.so").exists()) System.setProperty("org.xerial.snappy.use.systemlib", "true");
        byte[] in = new byte[2_000_000];
        Random r = new Random(7);
        for (int i = 0; i < in.length; i++) in[i] = (byte) (i / 100 + (r.nextInt(10) == 0 ? r.nextInt() : 0));
        byte[] out = org.xerial.snappy.Snappy.compress(in);
        System.out.println("compressed " + out.length + " valid " + org.xerial.snappy.Snappy.isValidCompressedBuffer(out));
        System.out.println("same " + Arrays.equals(in, org.xerial.snappy.Snappy.uncompress(out)));
        ByteBuffer a = ByteBuffer.allocateDirect(in.length).put(in).flip(), b = ByteBuffer.allocateDirect(org.xerial.snappy.Snappy.maxCompressedLength(in.length));
        System.out.println("direct " + org.xerial.snappy.Snappy.compress(a, b));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (SnappyOutputStream s = new SnappyOutputStream(bytes)) { s.write(in); }
        System.out.println("stream " + bytes.size() + " " + Arrays.equals(in, new SnappyInputStream(new ByteArrayInputStream(bytes.toByteArray())).readAllBytes()));
        int[] ints = new int[10000];
        for (int i = 0; i < ints.length; i++) ints[i] = i;
        System.out.println("shuffled " + Arrays.equals(ints, BitShuffle.unshuffleIntArray(BitShuffle.shuffle(ints))) + " " + BitShuffle.shuffle(ints)[0]);
    }
}
