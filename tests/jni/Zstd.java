// jars: zstd-jni-1.5.6-9.jar
// native: libzstd-jni-1.5.6-9.so
// timeout: 180
import com.github.luben.zstd.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

/** zstd-jni by its own library: levels, a dictionary, streams with worker threads and a checksum, direct buffers, a broken frame. */
public class Zstd {
    public static void main(String[] args) throws Exception {
        byte[] data = new byte[400_000];
        for (int i = 0; i < data.length; i++) data[i] = (byte) ("the quick brown fox ".charAt(i % 20) + (i / 5000) % 3);
        System.out.println(com.github.luben.zstd.Zstd.maxCompressionLevel());
        for (int level : new int[] { -5, 1, 3, 9, 19 }) {
            byte[] packed = com.github.luben.zstd.Zstd.compress(data, level);
            System.out.println(level + " " + packed.length + " " + com.github.luben.zstd.Zstd.getFrameContentSize(packed) + " " + Arrays.equals(data, com.github.luben.zstd.Zstd.decompress(packed, data.length)));
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZstdOutputStream out = new ZstdOutputStream(bytes, 5)) { out.setChecksum(true); out.setWorkers(2); for (int i = 0; i < data.length; i += 4000) out.write(data, i, 4000); }
        try (ZstdInputStream in = new ZstdInputStream(new ByteArrayInputStream(bytes.toByteArray()))) { System.out.println("stream " + Arrays.equals(data, in.readAllBytes())); }
        ZstdDictTrainer trainer = new ZstdDictTrainer(1 << 20, 4096);
        Random random = new Random(5);
        for (int i = 0; i < 2000; i++) trainer.addSample(("{\"id\":" + random.nextInt(100000) + ",\"name\":\"user" + random.nextInt(1000) + "\",\"active\":" + random.nextBoolean() + "}").getBytes());
        byte[] dict = trainer.trainSamples();
        byte[] one = "{\"id\":77,\"name\":\"user42\",\"active\":true}".getBytes();
        byte[] with = com.github.luben.zstd.Zstd.compressUsingDict(one, dict, 3);
        System.out.println("dictionary " + (with.length < com.github.luben.zstd.Zstd.compress(one).length) + " " + new String(com.github.luben.zstd.Zstd.decompress(with, dict, 200)));
        ByteBuffer from = ByteBuffer.allocateDirect(data.length); from.put(data).flip();
        ByteBuffer packed = com.github.luben.zstd.Zstd.compress(from, 3);
        System.out.println("buffers " + packed.remaining() + " " + com.github.luben.zstd.Zstd.decompress(packed, data.length).equals(ByteBuffer.wrap(data)));
        try { com.github.luben.zstd.Zstd.decompress(new byte[] { 1, 2, 3, 4, 5, 6, 7, 8, 9 }, 100); System.out.println("no exception"); } catch (ZstdException e) { System.out.println(e.getErrorCode() + " " + e.getMessage()); }
    }
}
