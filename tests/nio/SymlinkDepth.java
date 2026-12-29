import java.io.*;
import java.nio.file.*;

public class SymlinkDepth {
    public static void main(String[] args) throws Exception {
        Path top = Files.createTempDirectory("top"), child = Files.createDirectory(top.resolve("child"));
        Files.createSymbolicLink(child.resolve("up"), top);
        for (int k : new int[] {1, 39, 40, 41}) {
            File f = new File(top + "/child/up".repeat(k) + "/x");   // a name that is not there, under the links
            try {
                f.getCanonicalPath();
                System.out.println(k + " links: canonical, exists " + f.exists());
            } catch (IOException e) {
                System.out.println(k + " links: canonical refused, exists " + f.exists());
            }
        }
    }
}
