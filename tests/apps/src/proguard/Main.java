public class Main {
    static void prepare() throws Exception {
        javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "17", "-d", "in", "App.java");
        java.util.spi.ToolProvider.findFirst("jar").orElseThrow().run(System.out, System.err, "--create", "--file", "in.jar", "-C", "in", ".");
    }
    static void use(String jar) throws Exception {
        try (var z = new java.util.zip.ZipFile(jar)) { System.out.println(java.util.Collections.list(z.entries()).stream().map(e -> e.getName()).filter(n -> n.endsWith(".class")).count() + " classes left"); }
        try (var l = new java.net.URLClassLoader(new java.net.URL[] {java.nio.file.Path.of(jar).toUri().toURL()})) { l.loadClass("App").getMethod("main", String[].class).invoke(null, (Object) new String[0]); }
    }

    public static void main(String[] a) throws Exception {
        prepare();
        var c = new proguard.Configuration();
        try (var p = new proguard.ConfigurationParser(new String[] {"-injars", "in.jar", "-outjars", "out.jar", "-dontwarn", "-ignorewarnings", "-keep", "public class App { public static void main(java.lang.String[]); }"}, System.getProperties())) { p.parse(c); }
        new proguard.ProGuard(c).execute();
        use("out.jar");
    }
}
