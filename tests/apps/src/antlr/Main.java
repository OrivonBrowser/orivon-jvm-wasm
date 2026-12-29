import java.nio.file.*;
import java.util.*;
public class Main {
    public static void main(String[] a) throws Exception {
        var tool = new org.antlr.v4.Tool(new String[] {"-o", "gen", "-visitor", "Expr.g4"});
        tool.processGrammarsOnCommandLine();
        System.out.println("grammar errors: " + tool.getNumErrors());
        var files = new ArrayList<String>();
        try (var s = Files.list(Path.of("gen"))) { s.map(Path::toString).filter(f -> f.endsWith(".java")).sorted().forEach(files::add); }
        System.out.println(files);
        files.addAll(0, List.of("-d", "out", "-nowarn", "-cp", System.getProperty("java.class.path")));
        System.out.println(javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, files.toArray(new String[0])));
        var l = new java.net.URLClassLoader(new java.net.URL[] {Path.of("out").toUri().toURL()});
        var lc = l.loadClass("ExprLexer").getConstructor(org.antlr.v4.runtime.CharStream.class);
        var pc = l.loadClass("ExprParser").getConstructor(org.antlr.v4.runtime.TokenStream.class);
        var sb = new StringBuilder();
        for (int i = 1; i <= 400; i++) sb.append("x").append(i).append(" = ").append(i).append(" * (2 + ").append(i % 7).append(") - x").append(i - 1).append(" / 3;\n");
        var lexer = (org.antlr.v4.runtime.Lexer) lc.newInstance(org.antlr.v4.runtime.CharStreams.fromString("x0 = 1;\n" + sb));
        var parser = (org.antlr.v4.runtime.Parser) pc.newInstance(new org.antlr.v4.runtime.CommonTokenStream(lexer));
        var tree = (org.antlr.v4.runtime.tree.ParseTree) parser.getClass().getMethod("prog").invoke(parser);
        String text = tree.toStringTree(parser);
        System.out.println(parser.getNumberOfSyntaxErrors() + " " + tree.getChildCount() + " " + text.length() + " " + text.substring(0, 120));
    }
}
