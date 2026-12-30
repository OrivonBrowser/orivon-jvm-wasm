import org.jetbrains.kotlin.cli.common.ExitCode;
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler;
public class Main {
    public static void main(String[] a) throws Exception {
        String cp = System.getProperty("java.class.path");
        ExitCode code = new K2JVMCompiler().exec(System.err, "-no-stdlib", "-no-reflect", "-nowarn", "-jvm-target", "17", "-classpath", cp, "-d", "out", "Task.kt");
        System.out.println("compiler: " + code);
        try (var l = new java.net.URLClassLoader(new java.net.URL[] {java.nio.file.Path.of("out").toUri().toURL()})) {
            l.loadClass("TaskKt").getMethod("main").invoke(null);
        }
        System.exit(0);
    }
}
