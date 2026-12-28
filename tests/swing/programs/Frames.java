import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.*;
import javax.swing.*;

/** Several windows, their states and order, a popup outside of its window, the clipboard, AWT's own components and a file chooser. */
public class Frames {
    static void tell(JFrame f) {
        f.addWindowListener(new WindowAdapter() {
            @Override public void windowActivated(WindowEvent e) { System.out.println(f.getTitle() + " active"); }
            @Override public void windowIconified(WindowEvent e) { System.out.println(f.getTitle() + " minimised"); }
            @Override public void windowDeiconified(WindowEvent e) { System.out.println(f.getTitle() + " restored"); }
            @Override public void windowClosing(WindowEvent e) { System.out.println(f.getTitle() + " closing"); }
        });
        f.addWindowStateListener((e) -> System.out.println(f.getTitle() + " state " + e.getNewState() + " " + f.getSize().width + "x" + f.getSize().height));
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UIManager.put("TextArea.caretBlinkRate", 0);
            UIManager.put("TextField.caretBlinkRate", 0);
            JFrame one = new JFrame("One");
            tell(one);
            JTextArea text = new JTextArea("first line\nsecond line");
            JPopupMenu menu = new JPopupMenu();
            for (String name : new String[] {"alpha", "beta", "gamma", "delta", "epsilon", "zeta"}) menu.add(name).addActionListener((e) -> System.out.println("menu " + name));
            text.setComponentPopupMenu(menu);
            one.add(new JScrollPane(text));
            one.setBounds(20, 20, 220, 130);
            one.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

            JFrame two = new JFrame("Two");
            tell(two);
            two.setLayout(new FlowLayout());
            JButton choose = new JButton("Choose");
            choose.addActionListener((e) -> {
                JFileChooser files = new JFileChooser("/work");
                int answer = files.showOpenDialog(two);
                System.out.println("chosen " + (answer == JFileChooser.APPROVE_OPTION ? files.getSelectedFile() : "nothing"));
            });
            JButton paste = new JButton("Read");
            paste.addActionListener((e) -> {
                try {
                    System.out.println("clipboard " + Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor));
                } catch (Exception x) {
                    System.out.println("clipboard " + x);
                }
            });
            two.add(choose);
            two.add(paste);
            // AWT's own, which the toolkit draws with Swing's.
            TextField old = new TextField("old", 8);
            old.addActionListener((e) -> System.out.println("old " + old.getText()));
            two.add(old);
            Checkbox box = new Checkbox("AWT");
            box.addItemListener((e) -> System.out.println("box " + box.getState()));
            two.add(box);
            two.setBounds(300, 60, 300, 160);
            two.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            one.setVisible(true);
            two.setVisible(true);
        });
    }
}
