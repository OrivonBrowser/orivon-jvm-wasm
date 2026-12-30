import org.graalvm.polyglot.*;
import java.nio.file.*;
public class Main {
    public static void main(String[] a) throws Exception {
        try (Context c = Context.newBuilder("js").allowAllAccess(true).option("engine.WarnInterpreterOnly", "false").build()) {
            c.getBindings("js").putMember("sink", System.out);
            c.eval("js", "var out = function (x) { sink.println('' + x) };" + Files.readString(Path.of("task.js")));
        }
    }
}
