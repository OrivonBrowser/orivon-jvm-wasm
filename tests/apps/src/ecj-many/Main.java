import java.nio.file.*;
import java.util.*;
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

    public static void main(String[] a) throws Exception {
        generate(400);
        boolean ok = org.eclipse.jdt.core.compiler.batch.BatchCompiler.compile("-21 -g -d out gen", new PrintWriter(System.out, true), new PrintWriter(System.out, true), null);
        System.out.println(ok + " " + tree(Path.of("out"), ".class"));
    }
}
