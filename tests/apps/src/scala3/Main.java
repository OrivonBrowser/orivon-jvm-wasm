public class Main {
    public static void main(String[] a) throws Exception {
        String cp = System.getProperty("java.class.path");
        new java.io.File("out").mkdirs();
        dotty.tools.dotc.reporting.Reporter r = dotty.tools.dotc.Main.process(new String[] {"-classpath", cp, "-d", "out", "Task.scala"});
        System.out.println("errors: " + r.hasErrors());
        try (var l = new java.net.URLClassLoader(new java.net.URL[] {java.nio.file.Path.of("out").toUri().toURL()})) {
            l.loadClass("task").getMethod("main", String[].class).invoke(null, (Object) new String[0]);
        }
    }
}
