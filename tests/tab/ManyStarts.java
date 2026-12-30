import java.util.ArrayList;
import java.util.List;

/** Starts itself four times, one after another, without -Xmx, as a program that begins another Java does (many-starts.sh). */
public class ManyStarts {
    public static void main(String[] args) throws Exception {
        if (args.length > 0) {
            System.out.println("child: " + Runtime.getRuntime().maxMemory() / 1048576 + " MB");
            return;
        }
        int good = 0;
        String said = "";
        for (int i = 0; i < 4; i++) {
            List<String> command = new ArrayList<>(List.of(System.getProperty("java.home") + "/bin/java", "-cp", System.getProperty("java.class.path"), "ManyStarts", "child"));
            Process child = new ProcessBuilder(command).redirectErrorStream(true).start();
            String out = new String(child.getInputStream().readAllBytes()).strip();
            if (child.waitFor() == 0) good++;
            else said = " " + out.replace('\n', '|');
        }
        System.out.println(good + " of 4" + said);
    }
}
