import java.awt.BorderLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

/** A program with one window: a button that counts, and a close that ends it. */
public class Counter {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Counter");
            JLabel label = new JLabel("pressed 0 times", JLabel.CENTER);
            JButton button = new JButton("Press");
            int[] count = {0};
            button.addActionListener((event) -> { label.setText("pressed " + ++count[0] + " times"); System.out.println(label.getText()); });
            frame.add(button, BorderLayout.CENTER);
            frame.add(label, BorderLayout.SOUTH);
            frame.setSize(320, 200);
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.addWindowListener(new WindowAdapter() {
                @Override public void windowClosed(WindowEvent event) { System.out.println("closed"); System.exit(0); }
            });
            frame.setVisible(true);
            System.out.println("shown");
        });
    }
}
