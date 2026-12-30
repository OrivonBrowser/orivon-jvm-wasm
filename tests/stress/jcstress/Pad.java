import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassHierarchyResolver;
import java.lang.classfile.CodeBuilder;
import java.lang.classfile.CodeElement;
import java.lang.classfile.CodeTransform;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.Label;
import java.lang.classfile.instruction.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.*;
import org.openjdk.jcstress.infra.TestInfo;
import org.openjdk.jcstress.infra.runners.TestList;

/**
 * Pad <jar of the tests> <out jar> <0 or 1>: keeps every second actor of every test out of the compiler of hot methods, which leaves
 * alone what is longer than 8,000 bytes (max_code_size of port/jit/wasmJit.cpp). The actor, and the loop that calls it, get that much
 * code in front, jumped over. With 0 the first, third... actor is interpreted, with 1 the second, fourth...
 * The tests' jar is on the class path as well. The out jar holds only the classes that changed: it goes first on the class path.
 */
public class Pad {
    public static void main(String[] a) throws Exception {
        int which = Integer.parseInt(a[2]);
        Map<String, Set<String>> pad = new HashMap<>();
        try (ZipFile zip = new ZipFile(a[0])) {
            for (String t : TestList.tests()) {
                TestInfo f = TestList.getInfo(t);
                for (int i = which; i < f.actorNames().size(); i += 2) {
                    pad.computeIfAbsent(f.binaryName().replace('.', '/'), x -> new HashSet<>()).add(f.actorNames().get(i));
                    pad.computeIfAbsent(f.generatedRunner().replace('.', '/') + "$JcstressThread_" + f.actorNames().get(i), x -> new HashSet<>()).add("jcstress_stride_" + f.actorNames().get(i));
                }
            }
            ClassLoader loader = new java.net.URLClassLoader(new java.net.URL[] { Path.of(a[0]).toUri().toURL() });
            ClassFile files = ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(loader)
                .orElse(ClassHierarchyResolver.defaultResolver())), ClassFile.StackMapsOption.GENERATE_STACK_MAPS);
            int methods = 0, missing = 0;
            try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(Path.of(a[1])))) {
                for (var e : new TreeMap<>(pad).entrySet()) {
                    ZipEntry entry = zip.getEntry(e.getKey() + ".class");
                    if (entry == null) { missing++; continue; }
                    byte[] in = zip.getInputStream(entry).readAllBytes();
                    int[] count = {0};
                    byte[] changed = files.transformClass(files.parse(in), ClassTransform.transformingMethodBodies(
                        m -> e.getValue().contains(m.methodName().stringValue()) && ++count[0] > 0,
                        new CodeTransform() {
                            @Override public void atStart(CodeBuilder b) {
                                Label after = b.newLabel();
                                b.iconst_0().ifeq(after);
                                for (int i = 0; i < 8100; i++) b.nop();
                                b.labelBinding(after);
                            }
                            @Override public void accept(CodeBuilder b, CodeElement x) { b.with(x); }
                        }));
                    if (count[0] < e.getValue().size()) missing += e.getValue().size() - count[0];
                    methods += count[0];
                    out.putNextEntry(new ZipEntry(e.getKey() + ".class"));
                    out.write(changed);
                    out.closeEntry();
                }
            }
            System.out.println(methods + " methods padded, " + missing + " not found");
        }
    }
}
