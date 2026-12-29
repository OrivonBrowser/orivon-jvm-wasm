import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
/** Logs every key, mouse, wheel and focus event of a frame. "dump" prints and clears the log. On desktop, "do ..." lines make Robot act. */
public class Keys {
  static final StringBuilder LOG = new StringBuilder();
  static synchronized void log(String s) { LOG.append(s).append(';'); }
  static synchronized String take() { String s = LOG.toString(); LOG.setLength(0); return s; }
  static String mods(InputEvent e) { return InputEvent.getModifiersExText(e.getModifiersEx()); }
  public static void main(String[] a) throws Exception {
    JFrame f = new JFrame("Keys"); JPanel p = new JPanel(); JTextField t = new JTextField(20); p.add(t); JButton other = new JButton("other"); p.add(other);
    p.setPreferredSize(new Dimension(300, 200)); f.add(p); f.pack(); f.setVisible(true);
    KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> {
      String kind = e.getID() == KeyEvent.KEY_PRESSED ? "P" : e.getID() == KeyEvent.KEY_RELEASED ? "R" : "T";
      log(kind + " " + e.getKeyCode() + " " + (e.getKeyChar() == KeyEvent.CHAR_UNDEFINED ? "U" : String.valueOf((int) e.getKeyChar())) + " " + e.getKeyLocation() + " [" + mods(e) + "]" + (e.getID() == KeyEvent.KEY_PRESSED ? " ext=" + e.getExtendedKeyCode() + (e.isActionKey() ? " action" : "") : ""));
      return false; });
    MouseAdapter m = new MouseAdapter() {
      void m(String k, MouseEvent e) { log(k + " " + e.getButton() + " " + e.getX() + "," + e.getY() + " n" + e.getClickCount() + " [" + mods(e) + "]" + (e.isPopupTrigger() ? " popup" : "")); }
      public void mousePressed(MouseEvent e) { m("press", e); } public void mouseReleased(MouseEvent e) { m("release", e); } public void mouseClicked(MouseEvent e) { m("click", e); }
      public void mouseEntered(MouseEvent e) { m("enter", e); } public void mouseExited(MouseEvent e) { m("exit", e); }
      public void mouseDragged(MouseEvent e) { log("drag " + e.getX() + "," + e.getY() + " [" + mods(e) + "]"); }
      public void mouseWheelMoved(MouseWheelEvent e) { log("wheel rot=" + e.getWheelRotation() + " precise=" + e.getPreciseWheelRotation() + " units=" + e.getUnitsToScroll() + " type=" + e.getScrollType() + " [" + mods(e) + "]"); }
    };
    p.addMouseListener(m); p.addMouseMotionListener(m); p.addMouseWheelListener(m);
    f.addWindowFocusListener(new WindowAdapter() { public void windowGainedFocus(WindowEvent e) { log("focus+"); } public void windowLostFocus(WindowEvent e) { log("focus-"); } });
    t.requestFocusInWindow();
    var in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in));
    System.out.println("READY");
    for (String l; (l = in.readLine()) != null; ) {
      if (l.equals("dump")) { Thread.sleep(150); String s = take(); SwingUtilities.invokeAndWait(() -> {}); System.out.println("STATE text=" + t.getText().codePoints().mapToObj(Integer::toHexString).toList() + " focus=" + (t.isFocusOwner() ? "field" : other.isFocusOwner() ? "button" : "?") + " | " + s); }
      else if (l.equals("clear")) { SwingUtilities.invokeAndWait(() -> { t.setText(""); t.requestFocusInWindow(); }); Thread.sleep(150); take(); System.out.println("OK"); }
      else if (l.startsWith("do ")) { Robot r = new Robot(); r.setAutoDelay(20); for (String w : l.substring(3).split(" ")) {
          if (w.startsWith("+")) r.keyPress(Integer.parseInt(w.substring(1))); else if (w.startsWith("-")) r.keyRelease(Integer.parseInt(w.substring(1)));
          else if (w.startsWith("M")) { String[] q = w.substring(1).split(","); Point o = p.getLocationOnScreen(); r.mouseMove(o.x + Integer.parseInt(q[0]), o.y + Integer.parseInt(q[1])); }
          else if (w.startsWith("B")) r.mousePress(InputEvent.getMaskForButton(Integer.parseInt(w.substring(1)))); else if (w.startsWith("b")) r.mouseRelease(InputEvent.getMaskForButton(Integer.parseInt(w.substring(1))));
          else if (w.startsWith("W")) r.mouseWheel(Integer.parseInt(w.substring(1))); }
        r.waitForIdle(); Thread.sleep(300); System.out.println("OK"); }
    }
  }
}
