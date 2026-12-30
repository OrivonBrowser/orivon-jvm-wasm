import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;
import java.security.*;
import java.security.cert.*;
public class Main {
    public static void main(String[] a) throws Exception {
        sun("-genkeypair", "-keystore", "ks", "-storepass", "changeit", "-keypass", "changeit", "-alias", "k", "-keyalg", "RSA", "-keysize", "2048", "-dname", "CN=Test", "-validity", "100");
        try (var z = new ZipOutputStream(Files.newOutputStream(Path.of("in.jar")))) {
            for (int i = 0; i < 200; i++) { z.putNextEntry(new ZipEntry("e/" + i + ".txt")); z.write(("entry " + i).repeat(50).getBytes()); z.closeEntry(); }
        }
        var ks = KeyStore.getInstance(new java.io.File("ks"), "changeit".toCharArray());
        var chain = Arrays.stream(ks.getCertificateChain("k")).toList();
        var cp = java.security.cert.CertificateFactory.getInstance("X.509").generateCertPath(chain);
        var signer = new jdk.security.jarsigner.JarSigner.Builder((PrivateKey) ks.getKey("k", "changeit".toCharArray()), cp).build();
        try (var in = new ZipFile("in.jar"); var out = Files.newOutputStream(Path.of("signed.jar"))) { signer.sign(in, out); }
        int signed = 0, all = 0;
        try (var j = new JarFile("signed.jar", true)) {
            for (var e : Collections.list(j.entries())) {
                try (var in = j.getInputStream(e)) { in.readAllBytes(); }
                if (e.getName().startsWith("e/")) { all++; if (e.getCodeSigners() != null) signed++; }
            }
        }
        System.out.println(signed + " of " + all + " signed");
    }
    static void sun(String... args) throws Exception {
        var p = new ProcessBuilder();
        var cmd = new ArrayList<String>();
        cmd.add(System.getProperty("java.home") + "/bin/java"); cmd.add("-XX:-UsePerfData"); cmd.add("-Xlog:disable"); cmd.add("sun.security.tools.keytool.Main"); cmd.addAll(List.of(args));
        var pr = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        pr.getInputStream().readAllBytes();
        System.out.println("keytool " + args[0] + " -> " + pr.waitFor());
    }
}
