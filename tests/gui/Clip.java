import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.dnd.*;
import java.awt.event.*;
import javax.swing.*;
import java.awt.image.BufferedImage;
import java.util.*;
/** Clipboard and drag and drop within the program, driven by standard input. */
public class Clip {
  public static void main(String[] a) throws Exception {
    JFrame f = new JFrame("Clip"); JPanel p = new JPanel(); JTextField t = new JTextField("copy me please", 14); t.setDragEnabled(true); JTextField u = new JTextField(14); u.setDragEnabled(true);
    DefaultListModel<String> lm = new DefaultListModel<>(); lm.addElement("one"); lm.addElement("two"); DefaultListModel<String> rm = new DefaultListModel<>(); rm.addElement("z");
    JList<String> l = new JList<>(lm), r = new JList<>(rm); l.setDragEnabled(true); r.setDragEnabled(true); r.setDropMode(DropMode.INSERT);
    r.setTransferHandler(new TransferHandler() { public boolean canImport(TransferSupport s) { return s.isDataFlavorSupported(DataFlavor.stringFlavor); } public boolean importData(TransferSupport s) { try { rm.addElement((String) s.getTransferable().getTransferData(DataFlavor.stringFlavor)); return true; } catch (Exception e) { return false; } } });
    p.setLayout(null); t.setBounds(10, 10, 160, 24); u.setBounds(10, 40, 160, 24); l.setBounds(10, 80, 70, 60); r.setBounds(120, 80, 70, 60); p.add(t); p.add(u); p.add(l); p.add(r); p.setPreferredSize(new Dimension(220, 160)); f.add(p); f.pack(); f.setVisible(true);
    var in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in));
    System.out.println("READY");
    Clipboard c = Toolkit.getDefaultToolkit().getSystemClipboard();
    for (String s; (s = in.readLine()) != null; ) {
      try {
        if (s.startsWith("set ")) { c.setContents(new StringSelection(s.substring(4).replace("\\n", "\n")), null); System.out.println("OK"); }
        else if (s.equals("get")) { StringBuilder b = new StringBuilder("flavors=" + Arrays.stream(c.getAvailableDataFlavors()).map(x -> x.getMimeType().split(";")[0]).distinct().toList()); if (c.isDataFlavorAvailable(DataFlavor.stringFlavor)) b.append(" str=").append(((String) c.getData(DataFlavor.stringFlavor)).replace("\n", "\\n")); System.out.println("STATE " + b); }
        else if (s.equals("img")) { BufferedImage i = new BufferedImage(20, 20, 1); i.createGraphics().fillRect(0, 0, 20, 20); c.setContents(new Transferable() { public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[] {DataFlavor.imageFlavor}; } public boolean isDataFlavorSupported(DataFlavor x) { return x.equals(DataFlavor.imageFlavor); } public Object getTransferData(DataFlavor x) { return i; } }, null); Object back = c.isDataFlavorAvailable(DataFlavor.imageFlavor) ? c.getData(DataFlavor.imageFlavor) : "none"; System.out.println("STATE image back=" + (back instanceof Image im ? im.getWidth(null) + "x" + im.getHeight(null) : back)); }
        else if (s.equals("custom")) { DataFlavor mine = new DataFlavor("application/x-java-jvm-local-objectref;class=java.util.ArrayList"); ArrayList<String> al = new ArrayList<>(java.util.List.of("k")); c.setContents(new Transferable() { public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[] {mine}; } public boolean isDataFlavorSupported(DataFlavor x) { return x.equals(mine); } public Object getTransferData(DataFlavor x) { return al; } }, null); System.out.println("STATE custom back=" + (c.isDataFlavorAvailable(mine) ? c.getData(mine) : "none")); }
        else if (s.equals("state")) { Thread.sleep(400); System.out.println("STATE t=" + t.getText() + " u=" + u.getText() + " r=" + Collections.list(rm.elements()) + " l=" + Collections.list(lm.elements())); }
        else if (s.startsWith("drag ")) { String[] q = s.substring(5).split(" "); Robot rb = new Robot(); rb.setAutoDelay(30); Point o = p.getLocationOnScreen(); int x1 = o.x + Integer.parseInt(q[0]), y1 = o.y + Integer.parseInt(q[1]), x2 = o.x + Integer.parseInt(q[2]), y2 = o.y + Integer.parseInt(q[3]); rb.mouseMove(x1, y1); rb.mousePress(16); for (int i = 1; i <= 10; i++) rb.mouseMove(x1 + (x2 - x1) * i / 10, y1 + (y2 - y1) * i / 10); rb.mouseRelease(16); rb.waitForIdle(); Thread.sleep(300); System.out.println("OK"); }
        else if (s.equals("selall")) { SwingUtilities.invokeAndWait(() -> { t.requestFocusInWindow(); t.select(0, 7); }); System.out.println("OK"); }
      } catch (Exception e) { System.out.println("ERR " + e); }
    }
  }
}
