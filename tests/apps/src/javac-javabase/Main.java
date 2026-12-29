import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public class Main {
    static String tree(java.nio.file.Path root, String suffix) throws Exception {
        var md = java.security.MessageDigest.getInstance("SHA-256");
        var files = new java.util.ArrayList<String>();
        try (var s = java.nio.file.Files.walk(root)) { s.filter(java.nio.file.Files::isRegularFile).forEach(p -> { String r = root.relativize(p).toString(); if (r.endsWith(suffix)) files.add(r); }); }
        java.util.Collections.sort(files);
        for (String f : files) { md.update(f.getBytes()); md.update(java.nio.file.Files.readAllBytes(root.resolve(f))); }
        return files.size() + " files " + java.util.HexFormat.of().formatHex(md.digest(), 0, 12);
    }

    public static void main(String[] a) throws Exception {
        Path src = Path.of("src/java.base"), out = Path.of("out");
        List<String> files = new ArrayList<>();
        try (ZipFile z = new ZipFile("src.zip")) {
            for (var e : Collections.list(z.entries())) {
                if (e.isDirectory() || !e.getName().startsWith("java.base/")) continue;
                Path p = Path.of("src").resolve(e.getName());
                Files.createDirectories(p.getParent());
                try (var in = z.getInputStream(e)) { Files.copy(in, p); }
                if (p.toString().endsWith(".java") && !p.toString().contains("snippet-files")) files.add(p.toString());
            }
        }
        Collections.sort(files);
        System.out.println(files.size() + " sources");
        Files.write(Path.of("list"), files);
        var javac = java.util.spi.ToolProvider.findFirst("javac").orElseThrow();
        int rc = javac.run(System.out, System.err, "--system", "none", "--module-source-path", "src", "-d", "out", "-nowarn", "-XDsuppressNotes", "-g", "@list");
        System.out.println("javac " + rc + ": " + tree(out, ".class"));
    }
}
