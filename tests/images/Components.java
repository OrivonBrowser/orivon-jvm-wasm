// Swing's components painted into a picture with no window, in three looks, with a font read from a file.
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.plaf.FontUIResource;
import javax.swing.table.DefaultTableModel;
import javax.swing.tree.DefaultMutableTreeNode;

public class Components {
    static void layout(Component c) {
        c.doLayout();
        if (c instanceof Container k) for (Component child : k.getComponents()) layout(child);
    }

    static Font font;

    static void fonts(Component c) {
        c.setFont(font);
        if (c instanceof JComponent j && j.getBorder() instanceof TitledBorder t) t.setTitleFont(font);
        if (c instanceof Container k) for (Component child : k.getComponents()) fonts(child);
    }

    static void show(String name, JComponent c, int width, int height) {
        // Nimbus gives labels and titles a font of its own, which is not the same one on each computer.
        fonts(c);
        c.setSize(width, height);
        c.setOpaque(true);
        c.addNotify();
        layout(c);
        c.validate();
        layout(c);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        // Swing asks the system for this where there is one with a screen.
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        c.printAll(g);
        g.dispose();
        Dimension wanted = c.getPreferredSize();
        System.out.println("  " + name + " " + wanted.width + "x" + wanted.height + " " + Draw.sum(image));
    }

    static void look(String look, Font font) throws Exception {
        UIManager.setLookAndFeel(look);
        Components.font = font.deriveFont(12f);
        FontUIResource small = new FontUIResource(font.deriveFont(12f));
        for (Object key : new ArrayList<>(UIManager.getLookAndFeelDefaults().keySet())) {
            if (key.toString().toLowerCase(Locale.ROOT).endsWith("font")) UIManager.getLookAndFeelDefaults().put(key, small);
        }
        // Nimbus derives the others from this one.
        UIManager.getLookAndFeelDefaults().put("defaultFont", small);
        System.out.println(UIManager.getLookAndFeel().getName());
        show("button", new JButton("Press me"), 120, 30);
        JCheckBox box = new JCheckBox("Ticked", true);
        show("check box", box, 120, 24);
        show("radio", new JRadioButton("One of these"), 120, 24);
        JTextField field = new JTextField("some text");
        show("field", field, 160, 26);
        show("area", new JScrollPane(new JTextArea("one\ntwo\nthree\nfour\nfive\nsix\nseven")), 150, 80);
        show("combo", new JComboBox<>(new String[] {"first", "second"}), 130, 26);
        JList<String> list = new JList<>(new String[] {"alpha", "beta", "gamma", "delta"});
        list.setSelectedIndex(1);
        show("list", list, 120, 90);
        JTable table = new JTable(new DefaultTableModel(new Object[][] {{"a", 1}, {"b", 2}, {"c", 3}}, new Object[] {"Name", "Count"}));
        table.setRowSelectionInterval(2, 2);
        show("table", table, 200, 60);
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("root");
        root.add(new DefaultMutableTreeNode("leaf"));
        DefaultMutableTreeNode branch = new DefaultMutableTreeNode("branch");
        branch.add(new DefaultMutableTreeNode("twig"));
        root.add(branch);
        show("tree", new JTree(root), 150, 90);
        try {
            JSlider slider = new JSlider(0, 100, 30);
            slider.setMajorTickSpacing(25);
            slider.setPaintTicks(true);
            slider.setPaintLabels(true);
            show("slider", slider, 200, 50);
        } catch (HeadlessException e) {
            // Nimbus' asks where the mouse is, and OpenJDK refuses that anywhere without a screen.
            System.out.println("  slider " + e.getClass().getName());
        }
        JProgressBar bar = new JProgressBar(0, 10);
        bar.setValue(7);
        bar.setStringPainted(true);
        show("progress", bar, 150, 20);
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("One", new JLabel("first tab"));
        tabs.addTab("Two", new JLabel("second"));
        show("tabs", tabs, 180, 90);
        show("spinner", new JSpinner(new SpinnerNumberModel(5, 0, 10, 1)), 80, 26);
        JLabel html = new JLabel("<html><b>Bold</b> and <i>slanted</i><br><font color=red>red</font><ul><li>item</ul></html>");
        show("html", html, 160, 80);
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(new TitledBorder("A title"));
        GridBagConstraints at = new GridBagConstraints();
        at.insets = new Insets(3, 3, 3, 3);
        panel.add(new JLabel("Name"), at);
        at.gridx = 1;
        at.fill = GridBagConstraints.HORIZONTAL;
        at.weightx = 1;
        panel.add(new JTextField(8), at);
        at.gridy = 1;
        panel.add(new JButton("OK"), at);
        show("panel", panel, 220, 100);
    }

    public static void main(String[] args) throws Exception {
        Font font = Font.createFont(Font.TRUETYPE_FONT, new File("DejaVuSans.ttf"));
        SwingUtilities.invokeAndWait(() -> {
            try {
                look("javax.swing.plaf.metal.MetalLookAndFeel", font);
                look("javax.swing.plaf.nimbus.NimbusLookAndFeel", font);
                look("com.sun.java.swing.plaf.motif.MotifLookAndFeel", font);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }
}
