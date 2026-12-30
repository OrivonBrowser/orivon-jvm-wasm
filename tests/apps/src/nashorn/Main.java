import javax.script.*;
import java.nio.file.*;
public class Main {
    public static void main(String[] a) throws Exception {
        ScriptEngine e = new org.openjdk.nashorn.api.scripting.NashornScriptEngineFactory().getScriptEngine();
        e.put("sink", System.out);
        e.eval("var out = function (x) { sink.println('' + x) };" + Files.readString(Path.of("task.js")));
    }
}
