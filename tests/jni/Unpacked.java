// native: libunpacked.so unpacked.c
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * As a jar does that carries its Linux library: it writes it to a temporary file under a name of its own and calls
 * System.load on that. Here the file is this machine's Linux build, and what answers is the build in java.library.path.
 */
public class Unpacked {
    static native String from();

    public static void main(String[] args) throws Exception {
        Path carried = Path.of(System.getProperty("app"), "linux", "libunpacked.so");
        Path temp = Files.createTempFile("unpacked-1.2.3-5f0c7a-", "-libunpacked.so");
        Files.copy(carried, temp, StandardCopyOption.REPLACE_EXISTING);
        System.load(temp.toString());
        System.out.println(from());
        try {
            System.loadLibrary("nowhere");
        } catch (UnsatisfiedLinkError e) {
            System.out.println("missing " + e.getMessage().startsWith("no nowhere in java.library.path: "));
        }
        try {
            System.load(Path.of("/nowhere/libnone.so").toString());
        } catch (UnsatisfiedLinkError e) {
            System.out.println("missing " + e.getMessage().startsWith("Can't load library: "));
        }
    }
}
