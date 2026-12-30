import java.awt.*;
import java.util.concurrent.Callable;
public class AwtProbe {
  static void t(String n, Callable<Object> c) { try { System.out.println(n + ": ok " + c.call()); } catch (Throwable e) { System.out.println(n + ": " + e.getClass().getName() + " " + e.getMessage()); } }
  public static void main(String[] a) throws Exception {
    EventQueue.invokeAndWait(() -> {
      t("MenuBar", () -> { Frame f = new Frame(); MenuBar b = new MenuBar(); b.add(new Menu("m")); f.setMenuBar(b); f.pack(); f.dispose(); return ""; });
      t("MenuBarAfterShown", () -> { Frame f = new Frame(); f.setVisible(true); MenuBar b = new MenuBar(); b.add(new Menu("m")); f.setMenuBar(b); f.dispose(); return ""; });
      t("PopupMenu.show", () -> { Frame f = new Frame(); f.setSize(100, 100); f.setVisible(true); PopupMenu p = new PopupMenu(); p.add("x"); f.add(p); p.show(f, 5, 5); f.dispose(); return ""; });
      t("MenuItemAlone", () -> { MenuItem i = new MenuItem("x"); i.addNotify(); return ""; });
      t("Dialog", () -> { Dialog d = new Dialog((Frame) null, "d"); d.pack(); d.dispose(); return ""; });
      t("FileDialog", () -> { FileDialog d = new FileDialog((Frame) null, "open"); d.setModal(false); d.pack(); d.dispose(); return ""; });
      t("Window", () -> { Window w = new Window((Frame) null); w.setSize(10, 10); w.setVisible(true); w.dispose(); return ""; });
      t("SystemTray", () -> SystemTray.isSupported());
      t("Desktop", () -> Desktop.isDesktopSupported());
      t("Cursor", () -> Toolkit.getDefaultToolkit().createCustomCursor(new java.awt.image.BufferedImage(16, 16, 2), new Point(0, 0), "c"));
      t("Splash", () -> SplashScreen.getSplashScreen());
      t("Robot", () -> new Robot().getPixelColor(1, 1));
      t("MouseInfo", () -> MouseInfo.getPointerInfo() != null);
      t("Buttons", () -> MouseInfo.getNumberOfButtons() + " extra=" + Toolkit.getDefaultToolkit().areExtraMouseButtonsEnabled());
      t("Lock", () -> Toolkit.getDefaultToolkit().getLockingKeyState(java.awt.event.KeyEvent.VK_CAPS_LOCK));
      t("SysClipboard", () -> Toolkit.getDefaultToolkit().getSystemClipboard().getName());
      t("Selection", () -> Toolkit.getDefaultToolkit().getSystemSelection() != null);
      t("Print", () -> java.awt.print.PrinterJob.getPrinterJob().getClass().getSimpleName());
      t("PrintServices", () -> javax.print.PrintServiceLookup.lookupPrintServices(null, null).length);
      t("Mixers", () -> javax.sound.sampled.AudioSystem.getMixerInfo().length);
      t("Midi", () -> javax.sound.midi.MidiSystem.getMidiDeviceInfo().length);
      t("Synth", () -> { var s = javax.sound.midi.MidiSystem.getSynthesizer(); s.open(); s.close(); return ""; });
      t("Beep", () -> { Toolkit.getDefaultToolkit().beep(); return ""; });
      t("TaskBar", () -> Taskbar.isTaskbarSupported());
      t("Translucency", () -> { GraphicsDevice d = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice(); return d.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.TRANSLUCENT) + " " + d.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT) + " " + d.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT) + " fullscreen=" + d.isFullScreenSupported(); });
      t("Frame states", () -> Toolkit.getDefaultToolkit().isFrameStateSupported(Frame.MAXIMIZED_BOTH) + " " + Toolkit.getDefaultToolkit().isFrameStateSupported(Frame.ICONIFIED));
      t("AlwaysOnTop", () -> Toolkit.getDefaultToolkit().isAlwaysOnTopSupported());
      t("Modality", () -> Toolkit.getDefaultToolkit().isModalityTypeSupported(Dialog.ModalityType.DOCUMENT_MODAL));
    });
    System.exit(0);
  }
}
