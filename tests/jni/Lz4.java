// jars: lz4-java-1.8.0.jar
// native: liblz4-java.so
// timeout: 180
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.jpountz.lz4.*;
import net.jpountz.xxhash.*;

/** lz4-java by its own library: both compressors, arrays and direct buffers, a stream, the hashes; each beside its version in pure Java. */
public class Lz4 {
    public static void main(String[] args) throws Exception {
        byte[] data = new byte[300_000];
        for (int i = 0; i < data.length; i++) data[i] = (byte) ((i * 31L >> 5) ^ (i % 97));
        LZ4Factory nat = LZ4Factory.nativeInstance(), safe = LZ4Factory.safeInstance();
        System.out.println(nat + " " + LZ4Factory.fastestInstance());
        for (LZ4Compressor c : new LZ4Compressor[] { nat.fastCompressor(), nat.highCompressor(), nat.highCompressor(3) }) {
            byte[] packed = c.compress(data);
            // The fast one finds other matches where a word has 32 bits: only that it packs is the same.
            System.out.println((packed.length < data.length / 2) + " " + Arrays.equals(data, safe.fastDecompressor().decompress(packed, data.length)) + " " + Arrays.equals(data, nat.safeDecompressor().decompress(packed, data.length)));
        }
        ByteBuffer from = ByteBuffer.allocateDirect(data.length), to = ByteBuffer.allocateDirect(nat.fastCompressor().maxCompressedLength(data.length)), back = ByteBuffer.allocateDirect(data.length);
        from.put(data).flip();
        nat.fastCompressor().compress(from, to);
        to.flip();
        nat.fastDecompressor().decompress(to, back);
        from.flip(); back.flip();
        System.out.println("buffers " + from.equals(back));
        try { nat.safeDecompressor().decompress(new byte[] { (byte) 0xff, 1, 2 }, 100); System.out.println("no exception"); } catch (LZ4Exception e) { System.out.println(e.getMessage()); }
        XXHashFactory hash = XXHashFactory.nativeInstance(), slow = XXHashFactory.safeInstance();
        for (int i = 0; i < 40_000; i++) {
            int off = i % 1000, len = i % 333;
            if (hash.hash32().hash(data, off, len, i) != slow.hash32().hash(data, off, len, i) || hash.hash64().hash(data, off, len, i * 7919L) != slow.hash64().hash(data, off, len, i * 7919L)) throw new AssertionError(i);
        }
        System.out.println(Integer.toHexString(hash.hash32().hash(data, 0, data.length, 5)) + " " + Long.toHexString(hash.hash64().hash(data, 0, data.length, -5L)));
        StreamingXXHash64 stream = hash.newStreamingHash64(-5L);
        for (int i = 0; i < data.length; i += 1000) stream.update(data, i, 1000);
        System.out.println(Long.toHexString(stream.getValue()));
        var bytes = new java.io.ByteArrayOutputStream();
        try (var out = new LZ4FrameOutputStream(bytes)) { out.write(data); }
        try (var in = new LZ4FrameInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))) { System.out.println("frame " + Arrays.equals(data, in.readAllBytes())); }
    }
}
