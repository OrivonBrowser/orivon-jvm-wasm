import java.io.*;
import java.nio.file.*;

public class ListAfterDelete {
    public static void main(String[] args) throws Exception {
        Path d = Files.createTempDirectory("d");
        for (String n : new String[] {"a", "b", "c"}) Files.createFile(d.resolve(n));
        try (var s = Files.newDirectoryStream(d)) {
            Files.delete(d.resolve("b"));
            var names = new java.util.TreeSet<String>();
            for (Path p : s) names.add(p.getFileName().toString());
            System.out.println("listed after a delete: " + names);
        }
        try (var w = Files.walk(d)) {
            Files.delete(d.resolve("c"));
            System.out.println("walked " + w.count());
        } catch (UncheckedIOException e) {
            System.out.println("walk threw " + e.getCause().getClass().getSimpleName());
        }
    }
}
