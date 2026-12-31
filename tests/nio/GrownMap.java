// A file that grows is mapped again, larger, while the smaller mapping of it is in use: what programs that keep their data in a mapped file do.
// Without a unit that maps pages the second one needs the addresses behind the first (notes/host-faults/shared-map-of-a-grown-file.c).
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;

public class GrownMap {
    public static void main(String[] args) throws Exception {
        List<MappedByteBuffer> kept = new ArrayList<>();
        boolean all = true;
        try (var file = new RandomAccessFile("grows", "rw")) {
            for (int size = 1 << 20; size <= 64 << 20; size *= 2) {
                file.setLength(size);
                try {
                    var map = file.getChannel().map(FileChannel.MapMode.READ_WRITE, 0, size);
                    map.put(size - 1, (byte) 7);
                    kept.add(map);
                } catch (IOException e) {
                    all = false;
                    System.out.println(e.getMessage());
                    break;
                }
            }
            System.out.println("every size mapped beside the smaller ones: " + all);
            // With room for it from the start there is one mapping, and it is enough.
            kept.clear();
        }
        try (var file = new RandomAccessFile("large", "rw")) {
            file.setLength(64 << 20);
            var map = file.getChannel().map(FileChannel.MapMode.READ_WRITE, 0, 64 << 20);
            map.put((64 << 20) - 1, (byte) 7);
            System.out.println("mapped once at its largest: " + map.get((64 << 20) - 1));
        }
    }
}
