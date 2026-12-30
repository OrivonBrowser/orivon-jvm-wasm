import java.awt.*;
import java.awt.image.*;
import javax.swing.*;
/** Arguments: windows | big | anim <seconds> | buffer <seconds>. Prints facts. */
public class Stress {
  public static void main(String[] a) throws Exception {
    long t0 = System.currentTimeMillis();
    if (a[0].equals("windows")) {
      for (int i = 0; i < 20; i++) { JFrame f = new JFrame("w" + i); JLabel l = new JLabel("window " + i, JLabel.CENTER); l.setOpaque(true); l.setBackground(Color.getHSBColor(i / 20f, .5f, 1)); f.add(l); f.setSize(160, 100); f.setLocation(20 + (i % 5) * 170, 20 + (i / 5) * 110); f.setVisible(true); }
      Thread.sleep(3000); System.out.println("shown " + java.util.Arrays.stream(Window.getWindows()).filter(Window::isShowing).count() + " in " + (System.currentTimeMillis() - t0) + " ms");
      for (Window w : Window.getWindows()) w.dispose(); Thread.sleep(500); System.out.println("done");
    } else if (a[0].equals("big")) {
      JFrame f = new JFrame("big"); JPanel p = new JPanel() { protected void paintComponent(Graphics g) { super.paintComponent(g); for (int i = 0; i < 4000; i += 100) { g.setColor(Color.getHSBColor(i / 4000f, 1, 1)); g.fillRect(i, i, 100, 100); } g.setColor(Color.BLACK); g.drawString("corner", 3940, 3990); } };
      p.setPreferredSize(new Dimension(4000, 4000)); f.add(new JScrollPane(p)); f.setSize(4100, 4100); f.setVisible(true); Thread.sleep(1500);
      BufferedImage i = new BufferedImage(4000, 4000, 1); p.paint(i.getGraphics()); System.out.println("image " + Integer.toHexString(i.getRGB(3950, 3950)) + " frame " + f.getWidth() + "x" + f.getHeight() + " ms " + (System.currentTimeMillis() - t0)); f.dispose(); System.out.println("done");
    } else {
      int secs = Integer.parseInt(a[1]); JFrame f = new JFrame("anim"); long[] frames = new long[1]; long[] worst = new long[1];
      Canvas c = new Canvas(); JPanel p = new JPanel() { long n; protected void paintComponent(Graphics g) { super.paintComponent(g); n++; frames[0]++; g.setColor(Color.getHSBColor((n % 100) / 100f, 1, 1)); g.fillOval((int) (n * 7 % 600), (int) (n * 5 % 400), 80, 80); g.setColor(Color.BLACK); g.drawString("frame " + n, 10, 20); g.drawImage(new BufferedImage(64, 64, 1), 100, 100, null); } };
      boolean buf = a[0].equals("buffer");
      if (buf) { c.setPreferredSize(new Dimension(640, 480)); f.add(c); } else { p.setPreferredSize(new Dimension(640, 480)); f.add(p); }
      f.pack(); f.setVisible(true); Thread.sleep(500);
      if (buf) c.createBufferStrategy(2);
      javax.swing.Timer timer = new javax.swing.Timer(16, e -> p.repaint()); if (!buf) timer.start();
      long start = System.nanoTime(), last = start, report = start; long n = 0, prev = 0;
      while ((System.nanoTime() - start) / 1e9 < secs) {
        if (buf) { var bs = c.getBufferStrategy(); Graphics g = bs.getDrawGraphics(); n++; g.setColor(Color.WHITE); g.fillRect(0, 0, 640, 480); g.setColor(Color.getHSBColor((n % 100) / 100f, 1, 1)); g.fillOval((int) (n * 7 % 600), (int) (n * 5 % 400), 80, 80); g.dispose(); bs.show(); Toolkit.getDefaultToolkit().sync(); frames[0]++; Thread.sleep(16); }
        else Thread.sleep(200);
        if (System.nanoTime() - report >= 30_000_000_000L) { Runtime r = Runtime.getRuntime(); System.gc(); System.out.println("t=" + (System.nanoTime() - start) / 1_000_000_000 + "s fps=" + String.format("%.1f", (frames[0] - prev) / ((System.nanoTime() - report) / 1e9)) + " heap=" + (r.totalMemory() - r.freeMemory()) / 1024 + "k"); prev = frames[0]; report = System.nanoTime(); }
      }
      System.out.println("done frames=" + frames[0]); timer.stop(); f.dispose();
    }
    System.exit(0);
  }
}
