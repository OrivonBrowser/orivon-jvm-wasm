import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import java.io.*;
/** Windows and their states, driven by standard input; prints what Java sees. */
public class Win {
  static JFrame f, g; static JDialog dlg; static final StringBuilder LOG = new StringBuilder();
  static synchronized void log(String s) { LOG.append(s).append(';'); }
  static JFrame frame(String name, int w, int h, int x, int y) {
    JFrame r = new JFrame(name); JPanel p = new JPanel(); p.setBackground(name.equals("B") ? Color.CYAN : Color.ORANGE); r.add(p); r.setSize(w, h); r.setLocation(x, y);
    r.addWindowListener(new WindowAdapter() { public void windowClosing(WindowEvent e) { log(name + " closing"); } public void windowClosed(WindowEvent e) { log(name + " closed"); } public void windowIconified(WindowEvent e) { log(name + " iconified"); } public void windowDeiconified(WindowEvent e) { log(name + " deiconified"); }
      public void windowActivated(WindowEvent e) { log(name + " activated"); } public void windowDeactivated(WindowEvent e) { log(name + " deactivated"); } });
    r.addWindowStateListener(e -> log(name + " state " + e.getNewState()));
    r.addComponentListener(new ComponentAdapter() { public void componentResized(ComponentEvent e) { log(name + " resized " + r.getWidth() + "x" + r.getHeight()); } public void componentMoved(ComponentEvent e) { log(name + " moved " + r.getX() + "," + r.getY()); } });
    p.addMouseListener(new MouseAdapter() { public void mousePressed(MouseEvent e) { log(name + " press " + e.getX() + "," + e.getY()); } });
    return r;
  }
  static String st(Window w) { if (w == null) return "-"; return w.getWidth() + "x" + w.getHeight() + "@" + w.getX() + "," + w.getY() + (w.isShowing() ? "" : " hidden") + (w.isActive() ? " active" : "") + (w.isFocused() ? " focused" : "") + (w instanceof Frame fr ? " st=" + fr.getExtendedState() : ""); }
  public static void main(String[] a) throws Exception {
    var in = new BufferedReader(new InputStreamReader(System.in));
    EventQueue.invokeAndWait(() -> { f = frame("A", 300, 200, 20, 20); f.setVisible(true); });
    System.out.println("READY");
    for (String l; (l = in.readLine()) != null; ) {
      String cmd = l;
      try {
        if (cmd.equals("state")) { Thread.sleep(300); String[] s = new String[1]; EventQueue.invokeAndWait(() -> s[0] = "A " + st(f) + " | B " + st(g) + " | D " + st(dlg)); synchronized (Win.class) { System.out.println("STATE " + s[0] + " LOG " + LOG); LOG.setLength(0); } continue; }
        if (cmd.startsWith("robot ")) { Robot r = new Robot(); r.setAutoDelay(20); String[] w = cmd.substring(6).split(" "); r.mouseMove(Integer.parseInt(w[0]), Integer.parseInt(w[1])); r.mousePress(16); r.mouseRelease(16); r.waitForIdle(); System.out.println("OK"); continue; }
        if (cmd.equals("modal")) { EventQueue.invokeLater(() -> { dlg = new JDialog(f, "D", true); dlg.add(new JButton("ok")); dlg.setSize(150, 100); dlg.setLocation(100, 80); log("open"); dlg.setVisible(true); log("modal returned"); }); Thread.sleep(800); System.out.println("OK"); continue; }
        EventQueue.invokeAndWait(() -> {
          switch (cmd) {
            case "second" -> { g = frame("B", 200, 150, 250, 150); g.setVisible(true); }
            case "toFront" -> f.toFront(); case "toBack" -> f.toBack();
            case "onTop" -> f.setAlwaysOnTop(true); case "offTop" -> f.setAlwaysOnTop(false);
            case "max" -> f.setExtendedState(Frame.MAXIMIZED_BOTH); case "normal" -> f.setExtendedState(Frame.NORMAL); case "icon" -> f.setExtendedState(Frame.ICONIFIED);
            case "size" -> f.setSize(420, 260); case "move" -> f.setLocation(200, 120); case "hide" -> f.setVisible(false); case "show" -> f.setVisible(true);
            case "fs" -> GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().setFullScreenWindow(f);
            case "nofs" -> GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().setFullScreenWindow(null);
            case "undecorated" -> { g = frame("B", 200, 150, 250, 150); g.setUndecorated(true); g.setVisible(true); }
            case "shaped" -> { g = frame("B", 200, 150, 250, 150); g.setUndecorated(true); g.setShape(new java.awt.geom.Ellipse2D.Double(0, 0, 200, 150)); g.setVisible(true); }
            case "translucent" -> { g = frame("B", 200, 150, 100, 60); g.setUndecorated(true); g.setOpacity(0.5f); g.setVisible(true); }
            case "perpixel" -> { g = new JFrame("B"); g.setUndecorated(true); g.setBackground(new Color(0, 0, 0, 0)); JPanel p = new JPanel() { protected void paintComponent(Graphics gg) { gg.setColor(new Color(0, 0, 255, 128)); gg.fillRect(0, 0, 100, 100); gg.setColor(Color.RED); gg.fillRect(100, 0, 100, 100); } }; p.setOpaque(false); g.add(p); g.setSize(300, 150); g.setLocation(100, 60); g.setVisible(true); }
            case "dispose" -> g.dispose(); case "closedlg" -> dlg.dispose();
            case "exitonclose" -> f.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            case "donothing" -> f.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
            case "noresize" -> f.setResizable(false); case "minsize" -> f.setMinimumSize(new Dimension(350, 220));
            case "cursor" -> f.getContentPane().setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            case "quit" -> System.exit(7);
            default -> {}
          }
        });
        System.out.println("OK");
      } catch (Throwable t) { System.out.println("ERR " + t + " " + t.getCause()); }
    }
  }
}
