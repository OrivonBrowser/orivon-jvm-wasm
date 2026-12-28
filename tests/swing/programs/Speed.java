import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.swing.*;

/** What a picture costs: 1280x800 drawn anew whole and in part, and a long list scrolled. Numbers go to standard error. */
public class Speed {
    static volatile int colour = 0;

    static class Board extends JPanel {
        @Override
        protected void paintComponent(Graphics g) {
            Rectangle clip = g.getClipBounds();
            g.setColor(new Color(colour * 7919 & 0xffffff));
            g.fillRect(clip.x, clip.y, clip.width, clip.height);
            g.setColor(Color.WHITE);
            for (int y = 20; y < getHeight(); y += 20) {
                if (y + 20 >= clip.y && y - 20 <= clip.y + clip.height) g.drawString("A line of text at " + y + ", picture " + colour, 20, y);
            }
        }
    }

    static void time(String name, int times, Runnable act) throws Exception {
        for (int i = 0; i < times / 3; i++) EventQueue.invokeAndWait(act); // the hot methods are compiled by now
        long began = System.nanoTime();
        for (int i = 0; i < times; i++) EventQueue.invokeAndWait(act);
        System.err.printf("%s: %.1f ms each, drawing alone%n", name, (System.nanoTime() - began) / 1e6 / times);
    }

    /** With the page: each picture waits until the page has shown the one before. */
    static void shown(String name, int seconds, Runnable act) throws Exception {
        System.out.println("begin " + name);
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (System.nanoTime() < end) EventQueue.invokeAndWait(act);
        System.out.println("end " + name);
    }

    public static void main(String[] args) throws Exception {
        JFrame frame = new JFrame("Speed");
        frame.setUndecorated(true);
        Board board = new Board();
        String[] lines = new String[5000];
        for (int i = 0; i < lines.length; i++) lines[i] = "Line " + i + " of a long list, with some more words in it";
        JScrollPane list = new JScrollPane(new JList<>(lines));
        EventQueue.invokeAndWait(() -> {
            frame.setContentPane(board);
            frame.setBounds(0, 0, 1280, 800);
            frame.setVisible(true);
        });
        Runnable whole = () -> { colour++; board.paintImmediately(0, 0, 1280, 800); };
        Runnable part = () -> { colour++; board.paintImmediately(200, 200, 200, 100); };
        time("whole", 60, whole);
        time("part", 200, part);
        shown("whole", 5, whole);
        shown("part", 5, part);
        EventQueue.invokeAndWait(() -> { frame.setContentPane(list); frame.validate(); });
        JScrollBar bar = list.getVerticalScrollBar();
        Runnable scroll = () -> {
            bar.setValue((bar.getValue() + 48) % (bar.getMaximum() - bar.getVisibleAmount()));
            RepaintManager.currentManager(list).paintDirtyRegions();
        };
        time("scroll", 60, scroll);
        shown("scroll", 5, scroll);
        System.exit(0);
    }
}
