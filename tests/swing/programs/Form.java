import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/** A frame with the usual components, a dialog, a menu and a tip; what is done to them is printed. */
public class Form {
    static JFrame frame;

    static void build() {
        // A caret that blinks makes two pictures of one window.
        for (String kind : new String[] {"TextField", "TextArea"}) UIManager.put(kind + ".caretBlinkRate", 0);
        frame = new JFrame("Form");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        JTextField name = new JTextField(14);
        DefaultListModel<String> items = new DefaultListModel<>();
        for (String s : new String[] {"apple", "banana", "cherry", "damson", "elder", "fig", "grape", "hazel"}) items.addElement(s);
        JList<String> list = new JList<>(items);
        list.addListSelectionListener((e) -> { if (!e.getValueIsAdjusting()) System.out.println("selected " + list.getSelectedValue()); });
        JButton add = new JButton("Add");
        add.setToolTipText("Puts the name into the list");
        add.addActionListener((e) -> {
            items.addElement(name.getText());
            list.setSelectedIndex(items.size() - 1);
            list.ensureIndexIsVisible(items.size() - 1);
            System.out.println("added " + name.getText());
        });
        JComboBox<String> size = new JComboBox<>(new String[] {"small", "medium", "large"});
        size.addActionListener((e) -> System.out.println("size " + size.getSelectedItem()));
        JCheckBox ripe = new JCheckBox("Ripe");
        ripe.addActionListener((e) -> System.out.println("ripe " + ripe.isSelected()));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Name"));
        top.add(name);
        top.add(add);
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(size);
        bottom.add(ripe);
        JMenuBar bar = new JMenuBar();
        JMenu file = new JMenu("File");
        file.setMnemonic('F');
        JMenuItem ask = new JMenuItem("Clear...");
        ask.addActionListener((e) -> {
            int answer = JOptionPane.showConfirmDialog(frame, "Take everything out of the list?", "Clear", JOptionPane.YES_NO_OPTION);
            System.out.println("answer " + answer);
            if (answer == JOptionPane.YES_OPTION) items.clear();
        });
        file.add(ask);
        file.addSeparator();
        file.add(new JCheckBoxMenuItem("Sorted"));
        bar.add(file);
        frame.setJMenuBar(bar);
        frame.add(top, BorderLayout.NORTH);
        frame.add(new JScrollPane(list), BorderLayout.CENTER);
        frame.add(bottom, BorderLayout.SOUTH);
        frame.setSize(340, 300);
        frame.setLocation(40, 30);
        frame.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) { System.out.println("size " + frame.getWidth() + "x" + frame.getHeight()); }
        });
        frame.setVisible(true);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(Form::build);
    }
}
