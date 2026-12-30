import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.SystemFlavorMap;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DragSource;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.font.TextAttribute;
import java.awt.im.InputContext;
import java.awt.im.InputMethodHighlight;
import java.awt.image.BufferedImage;
import java.util.concurrent.Callable;

/** What AWT answers when it is asked what there is, of the members a program can reach. No numbers that are a screen's own. */
public class Answers extends Hands {
    private static void ask(String what, Callable<?> question) {
        String answer;
        try {
            answer = String.valueOf(question.call());
        } catch (Throwable e) {
            answer = e.getClass().getName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        }
        say(what + ": " + answer);
    }

    public static void main(String[] args) throws Exception {
        EventQueue.invokeAndWait(Answers::all);
        System.exit(0);
    }

    private static void all() {
        Toolkit t = Toolkit.getDefaultToolkit();
        ask("extra buttons", t::areExtraMouseButtonsEnabled);
        ask("three buttons at least", () -> MouseInfo.getNumberOfButtons() >= 3);
        ask("a pointer", () -> MouseInfo.getPointerInfo().getDevice() == GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice());
        ask("always on top", () -> t.isAlwaysOnTopSupported() | true);
        ask("dynamic layout", () -> {
            t.setDynamicLayout(true);
            return t.isDynamicLayoutActive() == (Boolean) t.getDesktopProperty("awt.dynamicLayoutSupported");
        });
        for (Dialog.ModalityType type : Dialog.ModalityType.values()) ask("modality " + type, () -> t.isModalityTypeSupported(type));
        ask("exclusion", () -> t.isModalExclusionTypeSupported(Dialog.ModalExclusionType.NO_EXCLUDE));
        ask("menu key", () -> InputEvent.getModifiersExText(t.getMenuShortcutKeyMaskEx()));
        for (int key : new int[] {KeyEvent.VK_CAPS_LOCK, KeyEvent.VK_NUM_LOCK, KeyEvent.VK_SCROLL_LOCK}) ask("lock " + KeyEvent.getKeyText(key), () -> t.getLockingKeyState(key));
        ask("lock of no lock", () -> t.getLockingKeyState(KeyEvent.VK_A));
        ask("kana lock", () -> t.getLockingKeyState(KeyEvent.VK_KANA_LOCK));
        ask("setting a lock", () -> {
            t.setLockingKeyState(KeyEvent.VK_CAPS_LOCK, false);
            return "";
        });
        ask("cursors of 24 by 24", () -> {
            Dimension d = t.getBestCursorSize(24, 24);
            return d.width >= 16 && d.height >= 16;
        });
        ask("cursor colours", () -> t.getMaximumCursorColors() > 1);
        BufferedImage dot = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        ask("a cursor of one's own", () -> {
            Cursor c = t.createCustomCursor(dot, new Point(3, 3), "dot");
            return c.getName() + " " + (c.getType() == Cursor.CUSTOM_CURSOR);
        });
        ask("a hot spot outside", () -> t.createCustomCursor(dot, new Point(300, 3), "dot"));
        ask("copy with no drop", () -> DragSource.DefaultCopyNoDrop != null);
        ask("a cursor of the system", () -> Cursor.getSystemCustomCursor("Invalid.32x32").getName());
        ask("clipboard", () -> t.getSystemClipboard().getName());
        ask("highlight", () -> t.mapInputMethodHighlight(InputMethodHighlight.SELECTED_RAW_TEXT_HIGHLIGHT) != null);
        ask("resolution", () -> t.getScreenResolution() > 0);
        ask("screen", () -> t.getScreenSize().equals(GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getBounds().getSize()));
        ask("colours", () -> t.getColorModel().getPixelSize());
        for (String name : new String[] {"awt.multiClickInterval", "awt.mouse.numButtons", "awt.wheelMousePresent", "awt.dynamicLayoutSupported", "DnD.Autoscroll.cursorHysteresis",
            "DnD.gestureMotionThreshold", "DnD.Autoscroll.initialDelay", "DnD.Autoscroll.interval", "DnD.isDragImageSupported", "win.defaultGUI.font", "no.such"}) {
            ask("property " + name, () -> t.getDesktopProperty(name) == null ? "none" : t.getDesktopProperty(name).getClass().getName());
        }

        Frame f = new Frame("Answers");
        Canvas c = new Canvas();
        f.add(c);
        f.setBounds(20, 20, 300, 200);
        f.setVisible(true);
        GraphicsConfiguration config = f.getGraphicsConfiguration();
        GraphicsDevice device = config.getDevice();
        ask("device", () -> device.getType() + " " + (device.getConfigurations().length > 0) + " " + (device.getBestConfiguration(new GraphicsConfigTemplate() {
            @Override
            public GraphicsConfiguration getBestConfiguration(GraphicsConfiguration[] all) {
                return all[0];
            }

            @Override
            public boolean isGraphicsConfigSupported(GraphicsConfiguration one) {
                return true;
            }
        }) != null));
        ask("display mode", () -> device.getDisplayMode().equals(device.getDisplayMode()) + " " + (device.getDisplayModes().length > 0));
        ask("setting the display mode it has", () -> {
            if (device.isDisplayChangeSupported()) device.setDisplayMode(device.getDisplayMode());
            return "";
        });
        ask("memory", () -> device.getAvailableAcceleratedMemory() != 0);
        ask("translucency", () -> {
            StringBuilder s = new StringBuilder();
            for (GraphicsDevice.WindowTranslucency kind : GraphicsDevice.WindowTranslucency.values()) s.append(device.isWindowTranslucencySupported(kind)).append(' ');
            return s.length() > 0;
        });
        ask("a volatile image", () -> config.createCompatibleVolatileImage(5, 5, Transparency.TRANSLUCENT).validate(config));
        ask("a compatible image", () -> config.createCompatibleImage(5, 5, Transparency.TRANSLUCENT).getTransparency());
        ask("transforms", () -> (config.getDefaultTransform().getScaleX() >= 1) + " " + (config.getNormalizingTransform() != null));
        ask("image capabilities", () -> config.getImageCapabilities() != null);
        ask("a buffer strategy", () -> {
            c.createBufferStrategy(2);
            Graphics g = c.getBufferStrategy().getDrawGraphics();
            g.dispose();
            c.getBufferStrategy().show();
            return c.getBufferStrategy().getCapabilities() != null;
        });
        ask("a flip nobody has", () -> {
            c.createBufferStrategy(2, new BufferCapabilities(new ImageCapabilities(true), new ImageCapabilities(true), BufferCapabilities.FlipContents.UNDEFINED));
            return "";
        });
        ask("input context", () -> InputContext.getInstance().getLocale() != null);
        ask("input method control", () -> InputContext.getInstance().getInputMethodControlObject());
        ask("a recogniser of drags", () -> DragSource.getDefaultDragSource().createDefaultDragGestureRecognizer(c, DnDConstants.ACTION_COPY, (e) -> { }) != null);
        ask("drag images", () -> {
            DragSource.isDragImageSupported();
            return "";
        });
        ask("a drop target", () -> new DropTarget(c, new DropTargetAdapter() {
            @Override
            public void drop(DropTargetDropEvent e) {
            }
        }).isActive());
        ask("natives of a flavour", () -> !((SystemFlavorMap) SystemFlavorMap.getDefaultFlavorMap()).getNativesForFlavor(DataFlavor.stringFlavor).isEmpty());
        ask("best text", () -> DataFlavor.selectBestTextFlavor(new DataFlavor[] {DataFlavor.stringFlavor, DataFlavor.getTextPlainUnicodeFlavor()}));
        ask("fonts of attributes", () -> new Font(java.util.Map.of(TextAttribute.FAMILY, "Dialog", TextAttribute.SIZE, 14f)).getSize());
        ask("focus", () -> KeyboardFocusManager.getCurrentKeyboardFocusManager().getDefaultFocusTraversalPolicy() != null);
        ask("events of a mouse with four buttons", () -> new MouseEvent(c, MouseEvent.MOUSE_PRESSED, 0, InputEvent.getMaskForButton(3), 1, 1, 1, false, 3).getButton());
        ask("an icon", () -> {
            f.setIconImages(java.util.List.of(dot, new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB)));
            return f.getIconImages().size();
        });
        ask("a window over all", () -> {
            Window w = new Window(f);
            w.setType(Window.Type.POPUP);
            w.setAlwaysOnTop(true);
            w.setBackground(new Color(0, 0, 0, 0));
            w.setBounds(50, 50, 20, 20);
            w.setVisible(true);
            boolean clear = !w.isOpaque();
            w.dispose();
            return clear;
        });
        ask("reparenting", () -> {
            Frame other = new Frame("Other");
            other.setBounds(200, 20, 200, 100);
            other.setVisible(true);
            other.add(c);
            other.validate();
            boolean there = c.isShowing() && c.getParent() == other;
            other.dispose();
            return there;
        });
        ask("order of components", () -> {
            Panel p = new Panel();
            Button a = new Button("a"), b = new Button("b");
            p.add(a);
            p.add(b);
            f.add(p);
            f.validate();
            p.setComponentZOrder(b, 0);
            return p.getComponentZOrder(a);
        });
        ask("print to a graphics", () -> {
            BufferedImage image = new BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB);
            Graphics g = image.createGraphics();
            f.printAll(g);
            f.paintAll(g);
            g.dispose();
            return "";
        });
        ask("a dialog with no owner", () -> {
            Dialog d = new Dialog((Window) null, "d");
            d.pack();
            d.dispose();
            return "";
        });
        ask("beep", () -> {
            t.beep();
            t.sync();
            return "";
        });
        ask("full screen", () -> {
            device.setFullScreenWindow(f);
            boolean is = device.getFullScreenWindow() == f;
            device.setFullScreenWindow(null);
            return is + " " + (device.getFullScreenWindow() == null);
        });
    }
}
