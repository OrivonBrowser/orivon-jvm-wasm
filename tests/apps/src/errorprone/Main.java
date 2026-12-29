public class Main {
    public static void main(String[] a) throws Exception {
        var compiler = javax.tools.ToolProvider.getSystemJavaCompiler();
        var diags = new javax.tools.DiagnosticCollector<javax.tools.JavaFileObject>();
        var fm = compiler.getStandardFileManager(diags, java.util.Locale.US, null);
        var opts = java.util.List.of("-d", "out", "-XDcompilePolicy=simple", "--should-stop=ifError=FLOW", "-processorpath", System.getProperty("java.class.path"), "-Xplugin:ErrorProne -XepAllDisabledChecksAsWarnings", "-XDaddTypeAnnotationsToSymbol=true");
        boolean ok = compiler.getTask(null, fm, diags, opts, null, fm.getJavaFileObjects("Sample.java")).call();
        System.out.println(ok);
        diags.getDiagnostics().stream().map(d -> d.getKind() + " " + d.getLineNumber() + " " + d.getMessage(java.util.Locale.US).lines().findFirst().orElse("")).sorted().forEach(System.out::println);
    }
}
