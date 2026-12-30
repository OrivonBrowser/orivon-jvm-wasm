import org.mozilla.javascript.*;
import java.nio.file.*;
public class Main {
    public static void main(String[] a) throws Exception {
        for (boolean compiled : new boolean[] {true, false}) {
            Context c = Context.enter();
            c.setLanguageVersion(Context.VERSION_ES6);
            c.setOptimizationLevel(compiled ? 9 : -1);
            Scriptable s = new org.mozilla.javascript.ImporterTopLevel(c);
            ScriptableObject.putProperty(s, "sink", Context.javaToJS(System.out, s));
            c.evaluateString(s, "var out = function (x) { sink.println('' + x) }; var Java = { type: function (n) { var p = Packages; n.split('.').forEach(function (k) { p = p[k] }); return p } };" + Files.readString(Path.of("task.js")), "task", 1, null);
            Context.exit();
        }
    }
}
