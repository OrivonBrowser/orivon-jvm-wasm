import java.nio.file.*;
import java.util.*;
import java.util.spi.ToolProvider;
import java.io.*;
public class Main {
    static String tree(java.nio.file.Path root, String suffix) throws Exception {
        var md = java.security.MessageDigest.getInstance("SHA-256");
        var files = new java.util.ArrayList<String>();
        try (var s = java.nio.file.Files.walk(root)) { s.filter(java.nio.file.Files::isRegularFile).forEach(p -> { String r = root.relativize(p).toString(); if (r.endsWith(suffix)) files.add(r); }); }
        java.util.Collections.sort(files);
        for (String f : files) { md.update(f.getBytes()); md.update(java.nio.file.Files.readAllBytes(root.resolve(f))); }
        return files.size() + " files " + java.util.HexFormat.of().formatHex(md.digest(), 0, 12);
    }

    static java.util.List<String> generate(int n) throws Exception {
        var dir = java.nio.file.Path.of("gen/p");
        java.nio.file.Files.createDirectories(dir);
        var files = new java.util.ArrayList<String>();
        for (int i = 0; i < n; i++) {
            String s = "package p;\nimport java.util.*;\nimport java.util.stream.*;\n"
                + "/** Class number " + i + ". */\npublic class C" + i + "<T extends Comparable<T>> {\n"
                + "  public record R(int a, String b) {}\n  public sealed interface S permits Sq, Ci {}\n  public record Sq(int s) implements S {}\n  public record Ci(int r) implements S {}\n"
                + "  /** Area. @param s shape @return area */\n  public static int area(S s) { return switch (s) { case Sq q -> q.s() * q.s(); case Ci c -> 3 * c.r() * c.r(); }; }\n"
                + "  /** Sum. @param xs numbers @return sum */\n  public int sum(List<? extends Number> xs) { int t = " + i + "; for (var x : xs) t += x.intValue(); return t; }\n"
                + "  public Map<String, List<R>> group(Stream<R> in) { return in.collect(Collectors.groupingBy(R::b, TreeMap::new, Collectors.toList())); }\n"
                + "  public T max(Collection<T> c) { T best = null; for (T t : c) if (best == null || t.compareTo(best) > 0) best = t; return best; }\n"
                + "  public String text(Object o) { if (o instanceof String s && s.length() > 2) return s.substring(1); try { return o.toString(); } catch (NullPointerException e) { return \"null\"; } finally { hashCode(); } }\n"
                + (i > 0 ? "  public int prev(List<Integer> l) { return new C" + (i - 1) + "<String>().sum(l); }\n" : "")
                + "}\n";
            var f = dir.resolve("C" + i + ".java");
            java.nio.file.Files.writeString(f, s);
            files.add(f.toString());
        }
        return files;
    }

    static int run(String tool, int show, String... args) {
        var t = ToolProvider.findFirst(tool);
        if (t.isEmpty()) { System.out.println(tool + ": absent"); return -1; }
        var o = new StringWriter(); var e = new StringWriter();
        int rc = t.get().run(new PrintWriter(o), new PrintWriter(e), args);
        System.out.println(tool + " " + String.join(" ", args).split(" @")[0] + " -> " + rc);
        o.toString().lines().limit(show).forEach(l -> System.out.println("  " + l));
        if (rc != 0) e.toString().lines().limit(5).forEach(l -> System.out.println("  ! " + l));
        return rc;
    }
    public static void main(String[] a) throws Exception {
        Locale.setDefault(Locale.US);
        var names = new ArrayList<String>();
        ServiceLoader.load(ToolProvider.class).forEach(t -> names.add(t.name()));
        Collections.sort(names);
        System.out.println(names);
        var files = generate(60);
        Files.write(Path.of("list"), files);
        run("javac", 3, "-d", "out", "-g", "@list");
        System.out.println(tree(Path.of("out"), ".class"));
        run("jar", 3, "--create", "--file", "p.jar", "--main-class", "p.C0", "--date", "2026-01-01T00:00:00Z", "-C", "out", ".");
        run("jar", 8, "--list", "--file", "p.jar");
        run("jar", 5, "--describe-module", "--file", "p.jar");
        run("javap", 40, "-c", "-p", "-cp", "p.jar", "p.C3");
        run("jdeps", 20, "-summary", "p.jar");
        run("jdeps", 20, "--print-module-deps", "p.jar");
        run("javadoc", 0, "-quiet", "-notimestamp", "-d", "doc", "-sourcepath", "gen", "p");
        System.out.println(Files.exists(Path.of("doc/p/C7.html")) + " " + Files.exists(Path.of("doc/index.html")));
        Files.createDirectories(Path.of("m/src/m"));
        Files.writeString(Path.of("m/src/module-info.java"), "module m { exports m; }");
        Files.writeString(Path.of("m/src/m/H.java"), "package m; public class H { public static void main(String[] a) { System.out.println(\"linked\"); } }");
        run("javac", 3, "-d", "m/out", "m/src/module-info.java", "m/src/m/H.java");
        run("jmod", 3, "create", "--class-path", "m/out", "--date", "2026-01-01T00:00:00Z", "m.jmod");
        run("jmod", 8, "list", "m.jmod");
        run("jlink", 5, "--module-path", "m.jmod", "--add-modules", "m", "--output", "img", "--no-header-files", "--no-man-pages");
        run("jpackage", 2, "--version");
        run("jfr", 2, "version");
    }
}
