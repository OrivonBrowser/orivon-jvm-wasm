import java.io.*;
import java.nio.file.*;

/** Small writes, small reads and one large read of a file, each timed: what a program that logs or keeps a database pays. */
public class FileIo {
    public static void main(String[] args) throws Exception {
        int n = 5000;
        File f = new File("fileio.bin");
        byte[] line = new byte[100], big = new byte[1 << 16];
        long t = System.nanoTime();
        try (var out = new FileOutputStream(f)) { for (int i = 0; i < n; i++) out.write(line); }
        t = told("writes of 100 bytes", t);
        long sum = 0;
        try (var r = new RandomAccessFile(f, "r")) { for (int i = 0; i < n; i++) { r.seek((i * 7919L % n) * 100); sum += r.read(line, 0, 8); } }
        t = told("seeks and reads of 8 bytes", t);
        try (var out = new FileOutputStream(f)) { for (int i = 0; i < 256; i++) out.write(big); }
        t = told("writes of 64 KiB", t);
        for (int k = 0; k < 4; k++) try (var in = new FileInputStream(f)) { for (int c; (c = in.read(big)) > 0; ) sum += c; }
        t = told("reads of 64 KiB, the file four times", t);
        System.out.println(sum);
    }
    static long told(String what, long since) { long now = System.nanoTime(); System.out.println("# " + what + ": " + (now - since) / 1000000 + " ms"); return now; }
}
