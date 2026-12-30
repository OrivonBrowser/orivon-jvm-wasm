// Agents and Instrumentation: premain, a retransformation and a redefinition while compiled frames of the method are on the stack
// and while other threads call it, the classes an agent appends to the class path, what Instrumentation says, self-attach.
// vm: -Djdk.attach.allowAttachSelf=true -XX:+EnableDynamicAgentLoading
// timeout: 200
import java.io.*;
import java.lang.instrument.*;
import java.lang.invoke.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.jar.*;

public class Instrument {
    static Instrumentation inst;
    public static void premain(String a, Instrumentation i) { System.out.println("premain " + a); inst = i; }
    public static void agentmain(String a, Instrumentation i) { System.out.println("agentmain " + a); attached = i; }
    static Instrumentation attached;

    static final class Target {
        static String who() { return "AAAA"; }
        final int v = 7;
        int twice() { return v * 2; }
        /** Calls who() in a loop, compiled, and stops where asked to, with its frame on the stack. */
        static String loop(Runnable midway, int n) {
            StringBuilder seen = new StringBuilder();
            String last = "";
            for (int i = 0; i < n; i++) {
                if (i == n / 2) midway.run();
                String w = who();
                if (!w.equals(last)) { seen.append(w).append(' '); last = w; }
            }
            return seen.toString().trim() + " and in this frame still " + "AAAA";
        }
    }

    static byte[] bytes() throws Exception { return Instrument.class.getResourceAsStream("Instrument$Target.class").readAllBytes(); }
    static byte[] swapped(byte[] b, String from, String to) {
        byte[] c = b.clone(), f = from.getBytes(StandardCharsets.UTF_8), t = to.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i + f.length <= c.length; i++) if (Arrays.equals(c, i, i + f.length, f, 0, f.length)) System.arraycopy(t, 0, c, i, t.length);
        return c;
    }
    static void jar(String name, Map<String, String> attributes, Map<String, byte[]> entries) throws Exception {
        Manifest m = new Manifest();
        m.getMainAttributes().putValue("Manifest-Version", "1.0");
        attributes.forEach(m.getMainAttributes()::putValue);
        try (JarOutputStream j = new JarOutputStream(new FileOutputStream(name), m)) {
            for (var e : entries.entrySet()) { j.putNextEntry(new JarEntry(e.getKey())); j.write(e.getValue()); j.closeEntry(); }
        }
    }

    public static void main(String[] args) throws Exception {
        String home = System.getProperty("java.home"), cp = System.getProperty("java.class.path");
        if (args.length == 0) {
            jar("agent.jar", Map.of("Premain-Class", "Instrument", "Agent-Class", "Instrument", "Can-Redefine-Classes", "true", "Can-Retransform-Classes", "true"), Map.of());
            for (String mode : new String[] {"compiled", "interpreted"}) {
                List<String> c = new ArrayList<>(List.of(home + "/bin/java", "-XX:-UsePerfData", "-javaagent:agent.jar=" + mode, "-cp", cp));
                if (mode.equals("interpreted")) c.add("-Xint");
                c.addAll(List.of("Instrument", "child"));
                Process p = new ProcessBuilder(c).redirectError(ProcessBuilder.Redirect.INHERIT).start();
                System.out.print(new String(p.getInputStream().readAllBytes()));
                System.out.println("[" + p.waitFor() + "]");
            }
            attach();
            return;
        }
        System.out.println("can redefine " + inst.isRedefineClassesSupported() + " retransform " + inst.isRetransformClassesSupported() + " prefix " + inst.isNativeMethodPrefixSupported());
        // Hot before anything is changed, so that there is compiled code to drop.
        for (int i = 0; i < 300; i++) Target.loop(() -> {}, 2000);
        System.out.println(Target.loop(() -> {}, 100000));
        AtomicBoolean stop = new AtomicBoolean();
        AtomicLong a = new AtomicLong(), b = new AtomicLong(), other = new AtomicLong();
        Thread[] ts = new Thread[3];
        for (int i = 0; i < ts.length; i++) (ts[i] = new Thread(() -> {
            while (!stop.get()) { String w = Target.who(); (w.equals("AAAA") ? a : w.equals("BBBB") || w.equals("CCCC") ? b : other).incrementAndGet(); }
        })).start();
        Thread.sleep(200);
        byte[] original = bytes();
        System.out.println(Target.loop(() -> {
            try { inst.redefineClasses(new java.lang.instrument.ClassDefinition(Target.class, swapped(original, "AAAA", "BBBB"))); }
            catch (Exception e) { throw new Error(e); }
        }, 100000).replace("still BBBB", "new BBBB"));
        System.out.println("after redefine " + Target.who() + " " + new Target().twice());
        ClassFileTransformer t = new ClassFileTransformer() {
            public byte[] transform(Module m, ClassLoader l, String n, Class<?> c, java.security.ProtectionDomain d, byte[] bytes) {
                return "Instrument$Target".equals(n) ? swapped(original, "AAAA", "CCCC") : null;
            }
        };
        inst.addTransformer(t, true);
        inst.retransformClasses(Target.class);
        System.out.println("after retransform " + Target.who());
        inst.removeTransformer(t);
        inst.retransformClasses(Target.class);
        System.out.println("transformer removed " + Target.who());
        for (int i = 0; i < 20; i++) inst.redefineClasses(new java.lang.instrument.ClassDefinition(Target.class, swapped(original, "AAAA", i % 2 == 0 ? "BBBB" : "CCCC")));
        System.out.println("after twenty " + Target.who());
        Thread.sleep(200);
        stop.set(true);
        for (Thread x : ts) x.join();
        System.out.println("threads saw old " + (a.get() > 0) + " new " + (b.get() > 0) + " other " + other.get());
        System.out.println(Target.loop(() -> {}, 100000).replace("still CCCC", "new CCCC"));
        try { inst.redefineClasses(new java.lang.instrument.ClassDefinition(Target.class, new byte[] {1, 2, 3, 4})); } catch (ClassFormatError e) { System.out.println("bad bytes: ClassFormatError"); }
        try { inst.redefineClasses(new java.lang.instrument.ClassDefinition(String.class, new byte[] {1})); } catch (Throwable e) { System.out.println("String with bad bytes: " + e.getClass().getSimpleName()); }
        System.out.println("modifiable " + inst.isModifiableClass(Target.class) + " " + inst.isModifiableClass(int.class) + " " + inst.isModifiableClass(int[].class));
        System.out.println("loaded " + (inst.getAllLoadedClasses().length > 300) + " " + (inst.getInitiatedClasses(null).length > 100) + " size " + (inst.getObjectSize(new long[100]) >= 800));
        jar("extra.jar", Map.of(), Map.of("appended.txt", "appended".getBytes()));
        jar("boot.jar", Map.of(), Map.of("booted.txt", "booted".getBytes()));
        System.out.println("before " + ClassLoader.getSystemResource("appended.txt"));
        inst.appendToSystemClassLoaderSearch(new JarFile("extra.jar"));
        System.out.println("after " + new String(ClassLoader.getSystemResourceAsStream("appended.txt").readAllBytes()));
        inst.appendToBootstrapClassLoaderSearch(new JarFile("boot.jar"));
        System.out.println("boot " + (ClassLoader.getSystemResourceAsStream("booted.txt") != null));
        inst.redefineModule(Object.class.getModule(), Set.of(), Map.of(), Map.of("java.lang", Set.of(Instrument.class.getModule())), Set.of(), Map.of());
        System.out.println("opened " + Object.class.getModule().isOpen("java.lang", Instrument.class.getModule()));
        System.out.println("done");
    }

    /** By hand what a profiler does: attach to this very process and load the agent. */
    static void attach() throws Exception {
        try {
            var vm = com.sun.tools.attach.VirtualMachine.attach(Long.toString(ProcessHandle.current().pid()));
            vm.loadAgent("agent.jar", "self");
            System.out.println("attached " + (attached != null) + " properties " + (vm.getSystemProperties().getProperty("java.version") != null));
            vm.detach();
            System.out.println("listed " + (com.sun.tools.attach.VirtualMachine.list().size() >= 0));
        } catch (Throwable e) { System.out.println("attach: " + e.getClass().getName() + ": " + e.getMessage()); }
    }
}
