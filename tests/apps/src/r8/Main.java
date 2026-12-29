import com.android.tools.r8.*;
import java.nio.file.*;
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
        R8.run(R8Command.builder().addProgramFiles(Path.of("in.jar"))
            .setDisableTreeShaking(false)
            .setMode(CompilationMode.RELEASE)
            .addProguardConfiguration(java.util.List.of("-keep class App { public static void main(java.lang.String[]); }", "-ignorewarnings", "-dontwarn **", "-dontobfuscate"), com.android.tools.r8.origin.Origin.unknown())
            .setOutput(Path.of("out.jar"), OutputMode.ClassFile).build());
        use("out.jar");
    }
}
