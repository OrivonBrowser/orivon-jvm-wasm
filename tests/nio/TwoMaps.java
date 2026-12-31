// One range of a file mapped twice by one program. Desktop Java gives two addresses; here both mappings are one piece of
// memory (java.mdx, "What differs"), and what one stores, keeps or loses on closing is as it is there.
// release: 25
import java.io.IOException;
import java.lang.foreign.Arena;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;

public class TwoMaps {
    public static void main(String[] args) throws IOException {
        Path f = Files.createTempFile("two", "maps");
        Files.write(f, new byte[70000]);
        try (var ch = FileChannel.open(f, READ, WRITE)) {
            var a = Arena.ofConfined();
            var b = Arena.ofConfined();
            var x = ch.map(FileChannel.MapMode.READ_WRITE, 0, 70000, a);
            var y = ch.map(FileChannel.MapMode.READ_WRITE, 0, 70000, b);
            System.out.println("same address " + (x.address() == y.address()) + ", overlap " + x.asOverlappingSlice(y).isPresent());
            x.set(JAVA_BYTE, 5, (byte) 7);
            System.out.println("second sees " + y.get(JAVA_BYTE, 5));
            a.close();
            y.set(JAVA_BYTE, 6, (byte) 9);
            System.out.println("after the first is closed " + y.get(JAVA_BYTE, 5) + " " + y.get(JAVA_BYTE, 6));
            var z = ch.map(FileChannel.MapMode.PRIVATE, 0, 70000, b);
            z.set(JAVA_BYTE, 5, (byte) 33);
            System.out.println("a private mapping leaves it " + y.get(JAVA_BYTE, 5));
            b.close();
        }
        System.out.println("on disk " + Files.readAllBytes(f)[5] + " " + Files.readAllBytes(f)[6]);
        Files.delete(f);
    }
}
