import javax.swing.*;
import javax.swing.table.*;
import javax.swing.tree.*;
import javax.swing.text.*;
import javax.swing.border.*;
import javax.swing.plaf.LayerUI;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.function.*;
import javax.imageio.ImageIO;

/** Every Swing component, driven by lines on standard input. The same program runs on desktop Java (acting with Robot) and in the tab (the page acts). */
public class Gallery {
  static final class Item { String name; Supplier<JComponent> make; String[] acts; Supplier<String> state; int w = 220, h = 120; }
  static final LinkedHashMap<String, Item> ITEMS = new LinkedHashMap<>();
  static final StringBuilder LOG = new StringBuilder();
  static void log(String s) { LOG.append(s).append(';'); }
  static JFrame frame; static JComponent cur; static String curName;

  static <T extends JComponent> void add(String name, Supplier<T> make, Function<T, String> state, String... acts) {
    Item it = new Item(); Object[] made = new Object[1];
    it.name = name; it.make = () -> { T c = make.get(); made[0] = c; return c; };
    @SuppressWarnings("unchecked") Supplier<String> st = () -> state.apply((T) made[0]);
    it.state = st; it.acts = acts; ITEMS.put(name, it);
  }
  static <T extends Item> void size(String name, int w, int h) { ITEMS.get(name).w = w; ITEMS.get(name).h = h; }

  static JPanel flow(JComponent... cs) { JPanel p = new JPanel(new FlowLayout()); for (JComponent c : cs) p.add(c); return p; }
  static Icon icon() { return new Icon() { public int getIconWidth() { return 16; } public int getIconHeight() { return 16; }
      public void paintIcon(Component c, Graphics g, int x, int y) { g.setColor(Color.RED); g.fillOval(x, y, 15, 15); } }; }

  static void items() {
    add("JButton", () -> { JButton b = new JButton("Press me", icon()); b.setMnemonic('P'); b.addActionListener(e -> log("action " + e.getActionCommand())); return b; }, b -> "" + b.getModel().isPressed(), "c:.5,.5", "c:.5,.5", "k:alt P");
    add("JToggleButton", () -> new JToggleButton("Toggle"), b -> "" + b.isSelected(), "c:.5,.5");
    add("JCheckBox", () -> new JCheckBox("Check box"), b -> "" + b.isSelected(), "c:.1,.5", "k:SPACE", "k:SPACE");
    add("JRadioButton", () -> { ButtonGroup g = new ButtonGroup(); JRadioButton a = new JRadioButton("one", true), b = new JRadioButton("two"); g.add(a); g.add(b); JPanel p = flow(a, b); p.putClientProperty("b", b); return p; }, p -> "" + ((JRadioButton) p.getClientProperty("b")).isSelected(), "c:.7,.15");
    add("JLabel", () -> new JLabel("<html><b>bold</b> <i>italic</i> <font color=red>red</font><br><u>under</u> &amp; &copy; \u00e9\u00e8</html>", icon(), JLabel.LEFT), l -> l.getText().length() + "");
    add("JTextField", () -> { JTextField t = new JTextField("hello", 14); t.addActionListener(e -> log("enter")); return flow(t); }, p -> { JTextField t = (JTextField) p.getComponent(0); return t.getText() + " " + t.getCaretPosition() + " sel=" + t.getSelectedText(); }, "c:.5,.1", "k:END", "t: world", "k:ENTER", "k:ctrl A");
    add("JPasswordField", () -> { JPasswordField t = new JPasswordField(12); return flow(t); }, p -> new String(((JPasswordField) p.getComponent(0)).getPassword()), "c:.5,.1", "t:secret");
    add("JTextArea", () -> { JTextArea t = new JTextArea("first line\nsecond line\nthird", 5, 16); return flow(new JScrollPane(t)); }, p -> { JTextArea t = (JTextArea) ((JScrollPane) p.getComponent(0)).getViewport().getView(); return t.getText().replace("\n", "|") + " " + t.getCaretPosition() + " sel=" + t.getSelectedText(); }, "c:.3,.2", "k:HOME", "t:x", "k:DOWN", "k:END", "t:y", "k:ENTER", "t:z", "k:BACK_SPACE", "dc:.2,.15");
    add("JFormattedTextField", () -> { JFormattedTextField t = new JFormattedTextField(java.text.NumberFormat.getIntegerInstance()); t.setValue(1234567); t.setColumns(12); return flow(t, new JTextField(4)); }, p -> "" + ((JFormattedTextField) p.getComponent(0)).getValue(), "c:.3,.1", "k:ctrl A", "t:42", "k:ENTER");
    add("JEditorPane", () -> { JEditorPane e = new JEditorPane("text/html", "<h2>Heading</h2><ul><li>one</li><li><a href='http://x/y'>link</a></li></ul><table border=1><tr><td>a</td><td>b</td></tr></table>"); e.setEditable(false); e.addHyperlinkListener(h -> { if (h.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED) log("link " + h.getDescription()); }); return new JScrollPane(e); }, s -> "ok", "c:.17,.55"); size("JEditorPane", 220, 150);
    add("RTF", () -> { JTextPane t = new JTextPane(); javax.swing.text.rtf.RTFEditorKit k = new javax.swing.text.rtf.RTFEditorKit(); t.setEditorKit(k); try { k.read(new ByteArrayInputStream("{\\rtf1\\ansi{\\fonttbl{\\f0 Dialog;}}\\f0 plain {\\b bold} {\\i italic}\\par second}".getBytes()), t.getDocument(), 0); } catch (Exception e) { log("rtf " + e); } return t; }, t -> { try { return t.getDocument().getText(0, t.getDocument().getLength()).replace("\n", "|"); } catch (Exception e) { return e.toString(); } });
    add("JTextPaneStyled", () -> { JTextPane t = new JTextPane(); StyledDocument d = t.getStyledDocument(); SimpleAttributeSet a = new SimpleAttributeSet(); try { d.insertString(0, "normal ", a); StyleConstants.setBold(a, true); StyleConstants.setForeground(a, Color.BLUE); d.insertString(d.getLength(), "blue bold ", a); StyleConstants.setUnderline(a, true); StyleConstants.setFontSize(a, 22); d.insertString(d.getLength(), "big", a); t.insertIcon(icon()); } catch (Exception e) { log("" + e); } return t; }, t -> t.getText());
    add("JComboBox", () -> { JComboBox<String> c = new JComboBox<>(new String[] {"alpha", "beta", "gamma", "delta"}); c.addActionListener(e -> log("sel " + c.getSelectedItem())); return flow(c); }, p -> "" + ((JComboBox<?>) p.getComponent(0)).getSelectedItem(), "c:.5,.1", "c:.5,.56", "k:DOWN");
    add("JComboBoxEditable", () -> { JComboBox<String> c = new JComboBox<>(new String[] {"one", "two"}); c.setEditable(true); c.setPreferredSize(new Dimension(150, 26)); return flow(c); }, p -> "" + ((JComboBox<?>) p.getComponent(0)).getSelectedItem(), "c:.4,.15", "k:ctrl A", "t:mine", "k:ENTER");
    add("JList", () -> { String[] v = new String[30]; for (int i = 0; i < 30; i++) v[i] = "item " + i; JList<String> l = new JList<>(v); return new JScrollPane(l); }, s -> { JList<?> l = (JList<?>) s.getViewport().getView(); return Arrays.toString(l.getSelectedIndices()) + " first=" + l.getFirstVisibleIndex(); }, "c:.3,.2", "k:shift DOWN", "k:shift DOWN", "w:.5,.5,3");
    add("JTable", () -> { DefaultTableModel m = new DefaultTableModel(new Object[][] {{"pear", 3, true}, {"apple", 10, false}, {"fig", 1, true}}, new Object[] {"Name", "Qty", "Ok"}) { public Class<?> getColumnClass(int c) { return c == 1 ? Integer.class : c == 2 ? Boolean.class : String.class; } }; JTable t = new JTable(m); t.setAutoCreateRowSorter(true); return new JScrollPane(t); }, s -> { JTable t = (JTable) s.getViewport().getView(); StringBuilder b = new StringBuilder(); for (int r = 0; r < t.getRowCount(); r++) { for (int c = 0; c < 3; c++) b.append(t.getValueAt(r, c)).append(','); b.append('|'); } return b.toString(); }, "c:.15,.08", "dc:.15,.25", "k:ctrl A", "t:kiwi", "k:ENTER", "c:.8,.25", "c:.5,.08");
    size("JTable", 280, 130);
    add("JTree", () -> { DefaultMutableTreeNode r = new DefaultMutableTreeNode("root"), a = new DefaultMutableTreeNode("branch"), b = new DefaultMutableTreeNode("leaf"); a.add(new DefaultMutableTreeNode("inner")); r.add(a); r.add(b); JTree t = new JTree(r); t.setEditable(true); return new JScrollPane(t); }, s -> { JTree t = (JTree) s.getViewport().getView(); return t.getRowCount() + " " + t.getSelectionPath(); }, "c:.3,.2", "k:RIGHT", "k:DOWN", "k:DOWN", "k:LEFT"); 
    add("JSpinner", () -> { JSpinner n = new JSpinner(new SpinnerNumberModel(5, 0, 100, 1)), d = new JSpinner(new SpinnerDateModel(new Date(0L), null, null, Calendar.DAY_OF_MONTH)), l = new JSpinner(new SpinnerListModel(new String[] {"a", "b", "c"})); n.setPreferredSize(new Dimension(60, 24)); d.setEditor(new JSpinner.DateEditor(d, "yyyy-MM-dd")); JPanel p = flow(n, d, l); return p; }, p -> "" + ((JSpinner) p.getComponent(0)).getValue(), "c:.3,.1", "k:UP", "k:UP", "k:UP", "k:DOWN"); size("JSpinner", 250, 90);
    add("JSlider", () -> { JSlider s = new JSlider(0, 100, 30); s.setMajorTickSpacing(25); s.setMinorTickSpacing(5); s.setPaintTicks(true); s.setPaintLabels(true); return s; }, s -> "" + s.getValue(), "c:.5,.3", "k:RIGHT", "k:END", "k:HOME", "d:.04,.3>.96,.3");
    add("JScrollBar", () -> { JScrollBar b = new JScrollBar(JScrollBar.HORIZONTAL, 10, 10, 0, 100); b.setPreferredSize(new Dimension(200, 18)); return flow(b); }, p -> "" + ((JScrollBar) p.getComponent(0)).getValue(), "c:.93,.12", "c:.93,.12", "c:.7,.12");
    add("JScrollPane", () -> { JTextArea t = new JTextArea(); for (int i = 0; i < 80; i++) t.append("line " + i + " and some words that go on to the right of the view\n"); t.setCaretPosition(0); return new JScrollPane(t); }, s -> s.getVerticalScrollBar().getValue() + " " + s.getHorizontalScrollBar().getValue(), "w:.5,.5,4", "w:.5,.5,-1", "c:.97,.5");
    add("JProgressBar", () -> { JProgressBar a = new JProgressBar(0, 100); a.setValue(40); a.setStringPainted(true); JProgressBar v = new JProgressBar(JProgressBar.VERTICAL); v.setValue(70); v.setPreferredSize(new Dimension(20, 70)); return flow(a, v); }, p -> "" + ((JProgressBar) p.getComponent(0)).getPercentComplete());
    add("JSeparator", () -> { JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.add(new JLabel("above")); p.add(new JSeparator()); p.add(new JLabel("below")); return p; }, p -> "ok");
    add("JTabbedPane", () -> { JTabbedPane t = new JTabbedPane(); t.addTab("One", icon(), new JLabel("first page")); t.addTab("Two", new JLabel("second page")); t.addTab("Three", new JLabel("third")); return t; }, t -> "" + t.getSelectedIndex(), "c:.45,.1", "k:RIGHT");
    add("JSplitPane", () -> { JSplitPane s = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JLabel("left side"), new JLabel("right side")); s.setDividerLocation(80); s.setOneTouchExpandable(true); return s; }, s -> "" + s.getDividerLocation(), "d:.38,.5>.7,.5");
    add("JToolBar", () -> { JToolBar t = new JToolBar(); JButton b = new JButton("New"); b.addActionListener(e -> log("new")); t.add(b); t.addSeparator(); t.add(new JButton(icon())); JPanel p = new JPanel(new BorderLayout()); p.add(t, BorderLayout.NORTH); return p; }, p -> "ok", "c:.1,.12");
    add("JMenuBar", () -> { JMenuBar mb = new JMenuBar(); JMenu f = new JMenu("File"); f.setMnemonic('F'); JMenuItem open = new JMenuItem("Open", icon()); open.setAccelerator(KeyStroke.getKeyStroke("ctrl O")); open.addActionListener(e -> log("open")); JCheckBoxMenuItem cb = new JCheckBoxMenuItem("Checked"); cb.addActionListener(e -> log("cb " + cb.isSelected())); JRadioButtonMenuItem rb = new JRadioButtonMenuItem("Radio"); rb.addActionListener(e -> log("rb")); JMenu sub = new JMenu("More"); JMenuItem deep = new JMenuItem("Deep"); deep.addActionListener(e -> log("deep")); sub.add(deep); f.add(open); f.add(cb); f.add(rb); f.addSeparator(); f.add(sub); mb.add(f); mb.add(new JMenu("Edit")); JPanel p = new JPanel(new BorderLayout()); p.add(mb, BorderLayout.NORTH); return p; }, p -> "ok", "c:.08,.07", "c:.2,.26", "k:ctrl O", "k:alt F", "k:DOWN", "k:ENTER", "c:.08,.07", "k:ESCAPE");
    size("JMenuBar", 220, 150);
    add("JPopupMenu", () -> { JLabel l = new JLabel("right click here", JLabel.CENTER); JPopupMenu m = new JPopupMenu(); JMenuItem a = new JMenuItem("Cut"), b = new JMenuItem("Paste"); a.addActionListener(e -> log("cut")); b.addActionListener(e -> log("paste")); m.add(a); m.add(b); l.setComponentPopupMenu(m); return l; }, l -> "ok", "rc:.3,.3", "k:DOWN", "k:DOWN", "k:ENTER");
    add("JToolTip", () -> { JButton b = new JButton("hover"); b.setToolTipText("<html>a <b>tip</b></html>"); ToolTipManager.sharedInstance().setInitialDelay(100); return flow(b); }, p -> "ok", "m:.5,.12", "s:700", "snapwin");
    add("JLayeredPane", () -> { JLayeredPane l = new JLayeredPane(); for (int i = 0; i < 3; i++) { JLabel a = new JLabel("layer " + i, JLabel.CENTER); a.setOpaque(true); a.setBackground(new Color(80 * i, 120, 200)); a.setBounds(10 + i * 30, 10 + i * 20, 90, 60); l.add(a, Integer.valueOf(i)); } return l; }, l -> "" + l.getComponentCount());
    add("JDesktopPane", () -> { JDesktopPane d = new JDesktopPane(); JInternalFrame f = new JInternalFrame("Inner", true, true, true, true); f.add(new JLabel("inside")); f.setBounds(10, 10, 150, 90); f.setVisible(true); d.add(f); return d; }, d -> { JInternalFrame[] a = d.getAllFrames(); if (a.length == 0) return "closed"; return a[0].getX() + "," + a[0].getY() + " max=" + a[0].isMaximum() + " icon=" + a[0].isIcon() + " " + a[0].getWidth(); }, "d:.25,.1>.4,.3", "c:.0,.0"); size("JDesktopPane", 260, 160);
    add("JLayer", () -> { int[] hits = new int[1]; LayerUI<JComponent> ui = new LayerUI<>() { public void paint(Graphics g, JComponent c) { super.paint(g, c); g.setColor(new Color(0, 255, 0, 60)); g.fillRect(0, 0, c.getWidth(), c.getHeight()); }
        public void installUI(JComponent c) { super.installUI(c); ((JLayer<?>) c).setLayerEventMask(AWTEvent.MOUSE_EVENT_MASK); }
        protected void processMouseEvent(MouseEvent e, JLayer<? extends JComponent> l) { if (e.getID() == MouseEvent.MOUSE_PRESSED) log("layer saw press"); } };
      JButton b = new JButton("under a layer"); b.addActionListener(e -> log("clicked")); return new JLayer<>(flow(b), ui); }, l -> "ok", "c:.5,.12");
    add("Borders", () -> { JPanel p = new JPanel(new GridLayout(3, 2, 3, 3)); Border[] bs = {new TitledBorder("Titled"), BorderFactory.createEtchedBorder(), BorderFactory.createBevelBorder(BevelBorder.RAISED), BorderFactory.createMatteBorder(2, 6, 2, 6, Color.ORANGE), BorderFactory.createDashedBorder(Color.BLACK, 4, 2), BorderFactory.createCompoundBorder(new LineBorder(Color.RED, 2, true), new EmptyBorder(2, 2, 2, 2))}; for (Border b : bs) { JLabel l = new JLabel("x"); l.setBorder(b); p.add(l); } return p; }, p -> "ok");
    add("JColorChooser", () -> new JColorChooser(Color.ORANGE), c -> "" + Integer.toHexString(c.getColor().getRGB()), "c:.1,.05", "c:.25,.3"); size("JColorChooser", 640, 360);
    add("JFileChooser", () -> { File d = new File("chooser"); d.mkdirs(); new File(d, "sub").mkdirs(); try { new FileWriter(new File(d, "a.txt")).close(); new FileWriter(new File(d, "b.dat")).close(); } catch (IOException e) { log("" + e); } JFileChooser f = new JFileChooser(d); f.addActionListener(e -> log(e.getActionCommand() + " " + (f.getSelectedFile() == null ? null : f.getSelectedFile().getName()))); return f; }, f -> "" + f.getCurrentDirectory().getName() + " " + (f.getSelectedFile() == null ? null : f.getSelectedFile().getName()), "snapwin"); size("JFileChooser", 520, 340);
  }

  /** AWT's own widgets, in a Frame of their own. */
  static Frame awt; static final Map<String, Component> A = new LinkedHashMap<>();
  static void awtFrame() {
    awt = new Frame("AWT"); awt.setLayout(null); awt.setSize(520, 460);
    try {
    MenuBar mb = new MenuBar(); Menu m = new Menu("Menu"); MenuItem mi = new MenuItem("Item", new MenuShortcut(KeyEvent.VK_I)); mi.addActionListener(e -> log("item")); CheckboxMenuItem ci = new CheckboxMenuItem("Tick"); ci.addItemListener(e -> log("tick " + ci.getState())); m.add(mi); m.add(ci); m.addSeparator(); Menu sm = new Menu("Sub"); sm.add("leaf"); sm.addActionListener(e -> log("leaf")); m.add(sm); mb.add(m); mb.setHelpMenu(new Menu("Help")); if (!Toolkit.getDefaultToolkit().getClass().getName().contains("Wasm")) awt.setMenuBar(mb); else log("nomenus");
    } catch (HeadlessException x) { log("nomenus"); }
    put("Label", new Label("a label"), 10, 10, 100, 24);
    Button b = new Button("Button"); b.addActionListener(e -> log("button")); put("Button", b, 120, 10, 90, 28);
    Checkbox c = new Checkbox("Checkbox"); c.addItemListener(e -> log("check " + c.getState())); put("Checkbox", c, 220, 10, 110, 24);
    CheckboxGroup g = new CheckboxGroup(); Checkbox r1 = new Checkbox("r1", g, true), r2 = new Checkbox("r2", g, false); r2.addItemListener(e -> log("r2 " + r2.getState())); put("r1", r1, 340, 10, 60, 24); put("r2", r2, 410, 10, 60, 24);
    Choice ch = new Choice(); ch.add("red"); ch.add("green"); ch.add("blue"); ch.addItemListener(e -> log("choice " + ch.getSelectedItem())); put("Choice", ch, 10, 50, 120, 26);
    java.awt.List l = new java.awt.List(4, true); for (int i = 0; i < 12; i++) l.add("row " + i); l.addItemListener(e -> log("list " + Arrays.toString(l.getSelectedIndexes()))); l.addActionListener(e -> log("listaction " + e.getActionCommand())); put("List", l, 150, 50, 120, 90);
    TextField tf = new TextField("field"); tf.addTextListener(e -> {}); tf.addActionListener(e -> log("tf " + tf.getText())); put("TextField", tf, 290, 50, 150, 26);
    TextArea ta = new TextArea("area\ntext", 4, 20); put("TextArea", ta, 10, 150, 200, 100);
    Scrollbar sb = new Scrollbar(Scrollbar.HORIZONTAL, 10, 20, 0, 100); sb.addAdjustmentListener(e -> log("scroll " + e.getValue())); put("Scrollbar", sb, 220, 150, 180, 18);
    ScrollPane sp = new ScrollPane(); Canvas big = new Canvas() { public void paint(Graphics g2) { for (int i = 0; i < 20; i++) { g2.setColor(i % 2 == 0 ? Color.PINK : Color.CYAN); g2.fillRect(i * 20, i * 20, 20, 20); } } public Dimension getPreferredSize() { return new Dimension(400, 400); } }; sp.add(big); put("ScrollPane", sp, 220, 180, 130, 100);
    Canvas cv = new Canvas() { public void paint(Graphics g2) { g2.setColor(Color.BLUE); g2.fillOval(5, 5, 70, 50); g2.setColor(Color.BLACK); g2.drawString("Canvas", 15, 70); } }; cv.addMouseListener(new MouseAdapter() { public void mousePressed(MouseEvent e) { log("canvas " + e.getX() + "," + e.getY() + " b" + e.getButton()); } }); cv.setBackground(Color.YELLOW); put("Canvas", cv, 370, 180, 100, 80);
    Panel p = new Panel(); p.setBackground(new Color(200, 220, 200)); p.add(new Button("in panel")); put("Panel", p, 10, 290, 200, 60);
    try {
    PopupMenu pm = new PopupMenu(); MenuItem q = new MenuItem("Popped"); q.addActionListener(e -> log("popped")); pm.add(q); Label pl = new Label("popup here"); if (!Toolkit.getDefaultToolkit().getClass().getName().contains("Wasm")) pl.add(pm); pl.addMouseListener(new MouseAdapter() { public void mouseReleased(MouseEvent e) { if (e.isPopupTrigger() || e.getButton() == 3) if (pm.getParent() != null) pm.show(pl, e.getX(), e.getY()); } public void mousePressed(MouseEvent e) { mouseReleased(e); } }); put("PopupMenu", pl, 230, 300, 100, 24);
    } catch (HeadlessException x) { log("nopopup"); }
    awt.addWindowListener(new WindowAdapter() { public void windowClosing(WindowEvent e) { log("closing"); awt.dispose(); } });
    awt.setVisible(true);
  }
  static void put(String n, Component c, int x, int y, int w, int h) { c.setBounds(x, y + 40, w, h); awt.add(c); A.put(n, c); }

  static String awtState() {
    StringBuilder s = new StringBuilder();
    for (var e : A.entrySet()) { Component c = e.getValue(); String v = c instanceof Checkbox k ? "" + k.getState() : c instanceof Choice k ? k.getSelectedItem() : c instanceof java.awt.List k ? Arrays.toString(k.getSelectedIndexes()) : c instanceof TextComponent k ? k.getText().replace("\n", "|") : c instanceof Scrollbar k ? "" + k.getValue() : c instanceof ScrollPane k ? k.getScrollPosition().x + "," + k.getScrollPosition().y : null; if (v != null) s.append(e.getKey()).append('=').append(v).append(' '); }
    return s.toString();
  }

  static BufferedImage paint(Component c) {
    BufferedImage i = new BufferedImage(Math.max(1, c.getWidth()), Math.max(1, c.getHeight()), BufferedImage.TYPE_INT_RGB); Graphics2D g = i.createGraphics(); g.setColor(Color.WHITE); g.fillRect(0, 0, i.getWidth(), i.getHeight()); c.printAll(g); g.dispose(); return i;
  }
  static String b64(BufferedImage i) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); ImageIO.write(i, "png", o); return Base64.getEncoder().encodeToString(o.toByteArray()); }

  static Robot robot;
  static int code(char ch) { return KeyEvent.getExtendedKeyCodeForChar(ch); }
  /** Desktop Java only: what the page does with its own input in the tab. */
  static void act(String spec, Component c) throws Exception {
    if (robot == null) { robot = new Robot(); robot.setAutoDelay(15); }
    int i = spec.indexOf(':'); String kind = spec.substring(0, i), rest = spec.substring(i + 1);
    if (kind.equals("t")) { for (char ch : rest.toCharArray()) { boolean shift = Character.isUpperCase(ch); if (shift) robot.keyPress(KeyEvent.VK_SHIFT); int k = ch == ' ' ? KeyEvent.VK_SPACE : code(Character.toLowerCase(ch)); robot.keyPress(k); robot.keyRelease(k); if (shift) robot.keyRelease(KeyEvent.VK_SHIFT); } }
    else if (kind.equals("k")) { String[] p = rest.split(" "); int[] ks = new int[p.length]; for (int j = 0; j < p.length; j++) ks[j] = p[j].equals("ctrl") ? KeyEvent.VK_CONTROL : p[j].equals("alt") ? KeyEvent.VK_ALT : p[j].equals("shift") ? KeyEvent.VK_SHIFT : KeyEvent.class.getField("VK_" + p[j]).getInt(null); for (int k : ks) robot.keyPress(k); for (int j = ks.length - 1; j >= 0; j--) robot.keyRelease(ks[j]); }
    else if (kind.equals("s")) Thread.sleep(Integer.parseInt(rest));
    else {
      String[] pts = rest.split(">"); Point[] q = new Point[2];
      for (int j = 0; j < pts.length; j++) { int jj = j; EventQueue.invokeAndWait(() -> { String[] a = pts[jj].split(","); q[jj] = at(a[0] + "," + a[1], c); }); }
      robot.mouseMove(q[0].x, q[0].y);
      int b1 = InputEvent.BUTTON1_DOWN_MASK, b3 = InputEvent.BUTTON3_DOWN_MASK;
      if (kind.equals("c") || kind.equals("dc") || kind.equals("rc")) { int b = kind.equals("rc") ? b3 : b1; for (int n = 0; n < (kind.equals("dc") ? 2 : 1); n++) { robot.mousePress(b); robot.mouseRelease(b); } }
      else if (kind.equals("d")) { robot.mousePress(b1); for (int n = 1; n <= 5; n++) robot.mouseMove(q[0].x + (q[1].x - q[0].x) * n / 5, q[0].y + (q[1].y - q[0].y) * n / 5); robot.mouseRelease(b1); }
      else if (kind.equals("w")) robot.mouseWheel(Integer.parseInt(rest.split(",")[2]));
    }
    Thread.sleep(400);
  }

  static void open(String name) {
    if (frame != null) { frame.dispose(); for (Window w : Window.getWindows()) if (w != awt) w.dispose(); }
    Item it = ITEMS.get(name); curName = name; LOG.setLength(0);
    frame = new JFrame(name); frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
    cur = it.make.get(); cur.setPreferredSize(new Dimension(it.w, it.h)); frame.setContentPane(new JPanel(new BorderLayout())); frame.getContentPane().add(cur); frame.pack(); frame.setLocation(0, 0); frame.setVisible(true); frame.toFront();
  }

  static Point at(String spec, Component c) { String[] p = spec.split(","); Point o = c.getLocationOnScreen(); return new Point(o.x + (int) (Double.parseDouble(p[0]) * c.getWidth()), o.y + (int) (Double.parseDouble(p[1]) * c.getHeight())); }

  public static void main(String[] args) throws Exception {
    SwingUtilities.invokeAndWait(Gallery::items);
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    System.out.println("READY laf=" + UIManager.getLookAndFeel().getName() + " " + String.join(",", ITEMS.keySet()));
    String line;
    while ((line = in.readLine()) != null) {
      String[] w = line.split(" ", 2); String arg = w.length > 1 ? w[1] : "";
      try {
        switch (w[0]) {
          case "open" -> { SwingUtilities.invokeAndWait(() -> open(arg)); Thread.sleep(150); System.out.println("OK " + String.join("\t", ITEMS.get(arg).acts)); }
          case "awt" -> { EventQueue.invokeAndWait(() -> { if (frame != null) frame.dispose(); LOG.setLength(0); awtFrame(); }); Thread.sleep(300); System.out.println("OK"); }
          case "where" -> { String[] a = arg.split(" "); Point[] p = new Point[1]; EventQueue.invokeAndWait(() -> { Component c = a[0].equals("-") ? cur : A.get(a[0]); Component top = a[0].equals("-") ? frame : awt; Point q = at(a[1], c), o = top.getLocationOnScreen(); p[0] = new Point(q.x - o.x, q.y - o.y); }); System.out.println("AT " + p[0].x + " " + p[0].y); }
          case "state" -> { Thread.sleep(100); String[] s = new String[1]; SwingUtilities.invokeAndWait(() -> s[0] = curName == null || arg.equals("awt") ? awtState() : ITEMS.get(curName).state.get()); System.out.println("STATE " + s[0] + " LOG " + LOG); }
          case "snap" -> { String[] s = new String[1]; SwingUtilities.invokeAndWait(() -> { try { s[0] = b64(paint(arg.equals("awt") ? awt : frame.getContentPane())); } catch (IOException e) { s[0] = e.toString(); } }); System.out.println("IMG " + s[0]); }
          case "windows" -> { StringBuilder b = new StringBuilder(); EventQueue.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x.isShowing()) b.append(x.getClass().getSimpleName()).append(' ').append(x.getWidth()).append('x').append(x.getHeight()).append(';'); }); System.out.println("WIN " + b); }
          case "sheet" -> { // every component laid out and painted, no window needed on screen
            for (var e : ITEMS.values()) { String[] s = new String[1]; SwingUtilities.invokeAndWait(() -> { try { JFrame f = new JFrame(); JComponent c = e.make.get(); c.setPreferredSize(new Dimension(e.w, e.h)); f.setContentPane(new JPanel(new BorderLayout())); f.getContentPane().add(c); f.setUndecorated(false); f.pack(); f.setVisible(true); s[0] = b64(paint(f.getContentPane())); f.dispose(); } catch (Throwable t) { s[0] = "FAIL " + t; } }); System.out.println("CELL " + e.name + " " + s[0]); } System.out.println("OK"); }
          case "act" -> { String[] a = arg.split(" ", 2); Component c = a[0].equals("-") ? cur : A.get(a[0]); act(a[1], c); System.out.println("OK"); }
          case "quit" -> System.exit(0);
          default -> System.out.println("ERR unknown");
        }
      } catch (Throwable t) { System.out.println("ERR " + t + " " + (t.getCause() != null ? t.getCause() : "")); t.printStackTrace(); }
    }
  }
}
