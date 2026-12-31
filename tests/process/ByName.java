import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** `java` started by its name alone, which the PATH finds: the second Java knows its own home, wherever it stands and whatever lies there. */
public class ByName {
    public static void main(String[] args) throws Exception {
        String home = System.getProperty("java.home");
        if (args.length > 0) { System.out.println("child, same home " + home.equals(args[0])); return; }
        start(home, new File("."), "java");
        // A folder of that name in the working folder is not it.
        Path other = Files.createTempDirectory("other");
        Files.createDirectory(other.resolve("java"));
        start(home, other.toFile(), "java");
        start(home, other.toFile(), home + "/bin/java");
    }

    static void start(String home, File folder, String command) throws Exception {
        String classes = new File(System.getProperty("java.class.path")).getAbsolutePath();
        Process p = new ProcessBuilder(command, "-cp", classes, "ByName", home).directory(folder).redirectErrorStream(true).start();
        System.out.print(new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
        System.out.println("ended " + p.waitFor());
    }
}
