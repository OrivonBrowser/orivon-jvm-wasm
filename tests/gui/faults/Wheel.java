import java.awt.*;
import java.awt.event.*;
/** The wheel over an AWT ScrollPane: standard input line "w" makes desktop Java turn it, "s" prints where it stands. */
public class Wheel {
  public static void main(String[] a) throws Exception {
    Frame f = new Frame("Wheel"); ScrollPane sp = new ScrollPane(); Canvas c = new Canvas() { public Dimension getPreferredSize() { return new Dimension(400, 400); }
      public void paint(Graphics g) { for (int i = 0; i < 20; i++) { g.setColor(i % 2 == 0 ? Color.PINK : Color.CYAN); g.fillRect(i * 20, i * 20, 20, 20); } } };
    StringBuilder log = new StringBuilder();
    sp.add(c); f.add(sp); f.setSize(200, 200); f.setVisible(true);
    if (a.length > 0) sp.addMouseWheelListener(e -> log.append("pane " + e.getScrollType() + " " + e.getScrollAmount() + " " + e.getUnitsToScroll() + ";"));
    var in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in));
    System.out.println("READY");
    for (String l; (l = in.readLine()) != null; ) {
      if (l.equals("w")) { Robot r = new Robot(); Point p = sp.getLocationOnScreen(); r.mouseMove(p.x + 60, p.y + 60); r.mouseWheel(2); r.waitForIdle(); Thread.sleep(300); System.out.println("OK"); }
      else if (l.equals("s")) System.out.println("STATE " + sp.getScrollPosition().y + " " + sp.getVAdjustable().getUnitIncrement() + " max=" + sp.getVAdjustable().getMaximum() + " vis=" + sp.getVAdjustable().getVisibleAmount() + " " + log);
      else if (l.equals("adj")) { EventQueue.invokeAndWait(() -> sp.getVAdjustable().setValue(50)); Thread.sleep(300); Point at = c.getLocation(); System.out.println("STATE pos=" + sp.getScrollPosition().y + " childY=" + at.y); }
      else if (l.equals("set")) { EventQueue.invokeAndWait(() -> sp.setScrollPosition(0, 50)); Thread.sleep(200); System.out.println("OK"); }
    }
  }
}
