import java.awt.*;
import javax.swing.*;
/** Says the screen's scale each time "s" is read; a frame with a line of one device pixel and text. */
public class Dense {
  public static void main(String[] a) throws Exception {
    JFrame f = new JFrame("Dense"); JPanel p = new JPanel() { protected void paintComponent(Graphics g) { super.paintComponent(g); g.setColor(Color.BLACK); g.drawString("density text AVA 0123", 10, 20); g.drawRect(10, 30, 100, 40); } };
    p.setPreferredSize(new Dimension(300, 120)); JButton b = new JButton("Press"); b.addActionListener(e -> System.out.println("STATE pressed")); p.setLayout(null); b.setBounds(120, 30, 90, 40); p.add(b); f.add(p); f.pack(); f.setVisible(true);
    System.out.println("READY");
    var in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in));
    while (in.readLine() != null) { var gc = f.getGraphicsConfiguration(); System.out.println("STATE scale=" + gc.getDefaultTransform().getScaleX() + " size=" + f.getSize().width + "x" + f.getSize().height + " screen=" + Toolkit.getDefaultToolkit().getScreenSize().width + "x" + Toolkit.getDefaultToolkit().getScreenSize().height); }
  }
}
