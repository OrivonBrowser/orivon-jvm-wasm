import java.awt.*;
import java.lang.reflect.Method;
import java.util.*;
import javax.swing.*;

/** Where the time of a 1280x800 picture goes: made ready and written by Java, and until the page has answered. */
public class Pipe {
    public static void main(String[] args) throws Exception {
        JFrame frame = new JFrame("Pipe");
        frame.setUndecorated(true);
        frame.setBounds(0, 0, 1280, 800);
        SwingUtilities.invokeAndWait(() -> frame.setVisible(true));
        Class<?> display = Class.forName("sun.awt.wasm.WasmDisplay");
        Method present = Arrays.stream(display.getMethods()).filter((m) -> m.getName().equals("present")).findFirst().orElseThrow();
        Method send = Arrays.stream(display.getMethods()).filter((m) -> m.getName().equals("send")).findFirst().orElseThrow();
        // A window of its own number, which no toolkit draws in.
        int id = 900;
        send.invoke(null, 1, id, 0, 0, 0, 0, null);
        send.invoke(null, 2, id, 0, 0, 1280, 800, null);
        send.invoke(null, 3, id, 1, 0, 0, 0, null);
        int[] pixels = new int[1280 * 800];
        for (boolean changed : new boolean[] {true, false}) {
            double in = 0, waited = 0;
            int n = 120;
            for (int i = 0; i < n; i++) {
                if (changed) Arrays.fill(pixels, i * 7919);
                else pixels[i] = i;
                long from = System.nanoTime();
                while (!(boolean) present.invoke(null, id, pixels, 1280, 800, true)) Thread.onSpinWait();
                long to = System.nanoTime();
                if (i >= 20) in += to - from;
            }
            System.err.printf("%s: %.1f ms each%n", changed ? "a whole picture, the wait for the page in it" : "one pixel changed", in / 1e6 / (n - 20));
        }
        // Without the wait: one picture, and time for the page to answer it.
        double alone = 0;
        for (int i = 0; i < 40; i++) {
            Arrays.fill(pixels, i * 104729);
            Thread.sleep(60);
            long from = System.nanoTime();
            present.invoke(null, id, pixels, 1280, 800, true);
            alone += System.nanoTime() - from;
        }
        System.err.printf("a whole picture, compared and written: %.1f ms each%n", alone / 1e6 / 40);
        System.exit(0);
    }
}
