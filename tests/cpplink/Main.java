import java.nio.file.*;

public class Main {
    static native String statics();
    static native String exceptions(int depth);
    static native void translated(int n);
    static native int locals();
    static native String threadLocals();
    static native String across(int x);
    static native String libc();

    public static void main(String[] args) throws Exception {
        String dir = System.getProperty("app");
        System.out.println("map " + System.mapLibraryName("one") + " " + System.mapLibraryName("a.b"));
        // By its path: the library it needs is found beside it, by the run path or java.library.path.
        System.load(dir + "/libone.so");
        System.loadLibrary("one");
        System.out.println(statics());
        for (int d : new int[] {0, 5, 200}) System.out.println(exceptions(d));
        for (int i = 0; i < 2000; i++) if (!exceptions(3).startsWith("deep 42 unwound 4")) throw new AssertionError(exceptions(3));
        System.out.println("exceptions hot");
        int caught = 0;
        for (int i = 0; i < 20000; i++) try { translated(i); } catch (IllegalStateException e) { if (e.getMessage().equals("deep 42")) caught++; }
        System.out.println("translated " + caught);
        System.out.println("locals " + locals() + " " + locals());
        Thread t = new Thread(() -> System.out.println("locals on another " + locals() + " " + locals()));
        t.start(); t.join();
        for (int i = 0; i < 3; i++) System.out.println(threadLocals());
        for (int i = 0; i < 100; i++) { Thread v = Thread.ofVirtual().start(Main::locals); v.join(); }
        System.out.println("virtual done");
        System.out.println(across(3));
        long sum = 0;
        for (int i = 0; i < 100000; i++) sum += across(i & 15).length();
        System.out.println("across hot " + sum);
        System.out.println(libc());
        for (String p : new String[] {dir + "/nothing.so", "libone.so"}) {
            try { System.load(p); System.out.println("loaded " + p); }
            catch (UnsatisfiedLinkError e) { System.out.println("UnsatisfiedLinkError " + e.getMessage().replace(dir, "DIR")); }
        }
        // A file that is no library of any machine, and a library for another one.
        Files.writeString(Path.of("junk.so"), "not a library");
        try { System.load(Path.of("junk.so").toAbsolutePath().toString()); System.out.println("loaded junk"); }
        catch (UnsatisfiedLinkError e) { System.out.println("junk: " + e.getMessage().replace(Path.of("").toAbsolutePath().toString(), "CWD")); }
        byte[] elf = new byte[64];
        elf[0] = 0x7f; elf[1] = 'E'; elf[2] = 'L'; elf[3] = 'F'; elf[4] = 2; elf[5] = 1; elf[6] = 1; elf[16] = 3; elf[18] = (byte) 243;
        Files.write(Path.of("libriscv.so"), elf);
        try { System.load(Path.of("libriscv.so").toAbsolutePath().toString()); System.out.println("loaded riscv"); }
        catch (UnsatisfiedLinkError e) { System.out.println("other machine: " + e.getMessage().replace(Path.of("").toAbsolutePath().toString(), "CWD")); }
    }
}
