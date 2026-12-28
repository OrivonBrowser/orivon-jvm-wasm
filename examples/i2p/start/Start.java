import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Starts the router over a folder a closed tab has left. The router writes its description of itself, router.info, over the
 * old one in pieces of a few bytes; a tab closed meanwhile leaves half of it, and the router then throws its keys away with
 * it and comes back as a stranger. Without the file it writes it again from the keys, so it never reads an old one.
 */
public class Start {
    public static void main(String[] args) throws IOException {
        Path data = Path.of(System.getProperty("i2p.dir.config"));
        if (Files.exists(data.resolve("router.keys.dat"))) Files.deleteIfExists(data.resolve("router.info"));
        net.i2p.router.Router.main(args);
    }
}
