import java.nio.file.*;
import java.util.*;
public class Main {
    public static void main(String[] a) throws Exception {
        System.out.println(org.javacc.parser.Main.mainProgram(new String[] {"-OUTPUT_DIRECTORY=gen", "-STATIC=false", "Calc.jj"}));
        var files = new ArrayList<String>();
        try (var s = Files.list(Path.of("gen"))) { s.map(Path::toString).filter(f -> f.endsWith(".java")).sorted().forEach(files::add); }
        files.addAll(0, List.of("-d", "out", "-nowarn"));
        System.out.println(javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, files.toArray(new String[0])));
        var l = new java.net.URLClassLoader(new java.net.URL[] {Path.of("out").toUri().toURL()});
        var c = l.loadClass("Calc");
        var sb = new StringBuilder("1");
        for (int i = 2; i < 3000; i++) sb.append(i % 3 == 0 ? "*" : "+").append("(").append(i).append("-1)");
        var p = c.getConstructor(java.io.Reader.class).newInstance(new java.io.StringReader(sb + "\n"));
        System.out.println(c.getMethod("line").invoke(p));
    }
}
