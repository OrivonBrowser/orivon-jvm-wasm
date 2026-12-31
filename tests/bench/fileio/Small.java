import java.io.*;

/** Small pieces printed and small files made, each timed: what the page of the docs says a print and a file call cost. Times go to standard error. */
public class Small {
    interface Work { void run() throws Exception; }

    static void told(String what, Work work) throws Exception {
        long from = System.nanoTime();
        work.run();
        System.err.printf("# %s: %d ms%n", what, (System.nanoTime() - from) / 1_000_000);
    }

    public static void main(String[] args) throws Exception {
        told("3000 println", () -> { for (int i = 0; i < 3000; i++) System.out.println("line " + i + " of some text that a program prints"); });
        told("3000 println through a buffer", () -> {
            var out = new PrintStream(new BufferedOutputStream(new FileOutputStream(FileDescriptor.out), 1 << 16));
            for (int i = 0; i < 3000; i++) out.println("line " + i + " of some text that a program prints");
            out.flush();
        });
        byte[] line = new byte[100];
        told("300 times: open, append, close", () -> { for (int i = 0; i < 300; i++) try (var out = new FileOutputStream("log.txt", true)) { out.write(line); } });
        told("300 files made and removed", () -> { for (int i = 0; i < 300; i++) { File f = new File("f" + i); f.createNewFile(); f.delete(); } });
        try (var out = new FileOutputStream("read.bin")) { out.write(new byte[10_000]); }
        told("10000 reads of one byte", () -> { try (var in = new FileInputStream("read.bin")) { while (in.read() >= 0) { } } });
    }
}
