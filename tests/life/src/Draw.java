import java.awt.*;
import javax.swing.*;

/** Back with a window: a square that moves forty times a second, and how often it was painted. */
public class Draw {
    static int at;
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JFrame f = new JFrame("life"); f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            JPanel p = new JPanel() { @Override protected void paintComponent(Graphics g) { super.paintComponent(g); g.setColor(Color.RED); g.fillRect(at % 300, 40, 50, 50); Back.drawn.incrementAndGet(); } };
            p.setPreferredSize(new Dimension(400, 200)); f.add(p); f.pack(); f.setVisible(true);
            new javax.swing.Timer(25, e -> { at += 3; p.repaint(); }).start();
        });
        Back.main(args);
    }
}
