import java.awt.*;
import java.awt.event.*;
import java.awt.print.*;
import java.net.URI;
import java.util.Arrays;
import javax.print.*;
import javax.sound.sampled.*;
import javax.swing.*;

/** With windows there: what a page still has not, and how a program is told. */
public class Refusals {
    interface Act { Object run() throws Throwable; }

    static void tell(String name, Act act) {
        try {
            System.out.println(name + ": " + act.run());
        } catch (Throwable t) {
            System.out.println(name + ": " + t.getClass().getName() + (t.getMessage() == null ? "" : ": " + t.getMessage().strip()));
        }
    }

    public static void main(String[] args) throws Exception {
        tell("headless", GraphicsEnvironment::isHeadless);
        tell("screens", () -> GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices().length);
        tell("screen", () -> Toolkit.getDefaultToolkit().getScreenSize());
        tell("robot", () -> { new Robot(); return "made"; });
        tell("tray", SystemTray::isSupported);
        tell("tray made", SystemTray::getSystemTray);
        tell("desktop", Desktop::isDesktopSupported);
        tell("desktop made", () -> { Desktop.getDesktop().browse(URI.create("http://localhost/")); return "opened"; });
        tell("taskbar", Taskbar::isTaskbarSupported);
        tell("printers", () -> PrintServiceLookup.lookupPrintServices(null, null).length);
        tell("printing", () -> { PrinterJob job = PrinterJob.getPrinterJob(); job.setPrintable((g, f, i) -> i == 0 ? Printable.PAGE_EXISTS : Printable.NO_SUCH_PAGE); job.print(); return "printed"; });
        tell("PostScript", () -> {
            var out = new java.io.ByteArrayOutputStream();
            PrinterJob job = PrinterJob.getPrinterJob();
            job.setPrintService(PrinterJob.lookupStreamPrintServices("application/postscript")[0].getPrintService(out));
            job.setPrintable((g, f, i) -> {
                if (i > 0) return Printable.NO_SUCH_PAGE;
                g.drawString("printed", 100, 100);
                return Printable.PAGE_EXISTS;
            });
            job.print();
            return out.toString("ISO-8859-1").lines().findFirst().orElse("nothing");
        });
        tell("own cursor", () -> Toolkit.getDefaultToolkit().createCustomCursor(new java.awt.image.BufferedImage(16, 16, 2), new Point(), "mine").getType());
        tell("drop target", () -> { new java.awt.dnd.DropTarget(new JLabel(), new java.awt.dnd.DropTargetAdapter() { public void drop(java.awt.dnd.DropTargetDropEvent e) { } }); return "set"; });
        tell("sound", () -> AudioSystem.getMixerInfo().length);
        tell("clip", () -> AudioSystem.getClip().getClass());
        tell("splash", () -> SplashScreen.getSplashScreen());
        tell("full screen", () -> GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().isFullScreenSupported());
        tell("looks", () -> Arrays.stream(UIManager.getInstalledLookAndFeels()).map(UIManager.LookAndFeelInfo::getName).toList());
        tell("system look", UIManager::getSystemLookAndFeelClassName);
        tell("fonts", () -> Arrays.toString(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        tell("lock keys", () -> Toolkit.getDefaultToolkit().getLockingKeyState(KeyEvent.VK_CAPS_LOCK));
        tell("cursor size", () -> Toolkit.getDefaultToolkit().getBestCursorSize(32, 32));
        for (String name : new String[] {"javafx.scene.web.WebView", "javafx.scene.media.Media"}) tell(name, () -> Class.forName(name));
        tell("3D", () -> javafx.application.Platform.isSupported(javafx.application.ConditionalFeature.SCENE3D));
        System.out.println("end");
        System.exit(0);
    }
}
