import java.awt.*;
import java.awt.font.*;
import javax.swing.*;
public class Probe {
  public static void main(String[] a) throws Exception {
    Font f = new Font("Dialog", Font.BOLD, 12);
    Graphics2D g = new java.awt.image.BufferedImage(10, 10, 1).createGraphics();
    for (Font x : new Font[] {f, new Font("Dialog", Font.PLAIN, 12), new Font("Monospaced", 0, 12), new Font("Serif", Font.ITALIC, 24)}) {
      FontMetrics m = g.getFontMetrics(x);
      System.out.println(x.getName() + " " + x.getFontName() + " w=" + m.stringWidth("Press me item 0123456789") + " h=" + m.getHeight() + " asc=" + m.getAscent() + " frac=" + x.getStringBounds("Press me item 0123456789", new FontRenderContext(null, false, true)).getWidth());
    }
    System.out.println("aa=" + Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints") + " hint=" + g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING) + " frc=" + g.getFontRenderContext().usesFractionalMetrics());
    System.out.println(String.join(",", GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
    System.out.println(Toolkit.getDefaultToolkit().getClass().getName() + " dpi=" + Toolkit.getDefaultToolkit().getScreenResolution() + " screen=" + Toolkit.getDefaultToolkit().getScreenSize() + " " + UIManager.getSystemLookAndFeelClassName() + " cross=" + UIManager.getCrossPlatformLookAndFeelClassName());
    for (var l : UIManager.getInstalledLookAndFeels()) System.out.println("laf " + l.getName() + " " + l.getClassName());
    System.exit(0);
  }
}
