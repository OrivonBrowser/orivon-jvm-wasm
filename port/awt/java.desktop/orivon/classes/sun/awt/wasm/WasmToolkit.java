/*
 * browser-jvm: AWT for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */
package sun.awt.wasm;

import java.awt.CheckboxMenuItem;
import java.awt.AWTException;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dialog;
import java.awt.FileDialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Image;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.awt.Menu;
import java.awt.MenuBar;
import java.awt.MenuComponent;
import java.awt.MenuItem;
import java.awt.Point;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemColor;
import java.awt.SystemTray;
import java.awt.Taskbar;
import java.awt.TextComponent;
import java.awt.Toolkit;
import java.awt.TrayIcon;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.ClipboardOwner;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.dnd.DragGestureEvent;
import java.awt.dnd.DragGestureListener;
import java.awt.dnd.DragGestureRecognizer;
import java.awt.dnd.DragSource;
import java.awt.dnd.DropTarget;
import java.awt.dnd.MouseDragGestureRecognizer;
import java.awt.dnd.peer.DragSourceContextPeer;
import java.awt.event.KeyEvent;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.font.TextAttribute;
import java.awt.im.InputMethodHighlight;
import java.awt.im.spi.InputMethodDescriptor;
import java.awt.peer.CheckboxMenuItemPeer;
import java.awt.peer.DesktopPeer;
import java.awt.peer.FileDialogPeer;
import java.awt.peer.FontPeer;
import java.awt.peer.MenuBarPeer;
import java.awt.peer.MenuItemPeer;
import java.awt.peer.MenuPeer;
import java.awt.peer.PopupMenuPeer;
import java.awt.peer.SystemTrayPeer;
import java.awt.peer.TaskbarPeer;
import java.awt.peer.TrayIconPeer;
import java.util.Map;

import javax.swing.text.JTextComponent;

import sun.awt.datatransfer.DataTransferer;
import sun.lwawt.LWComponentPeer;
import sun.lwawt.LWCursorManager;
import sun.lwawt.LWToolkit;
import sun.lwawt.LWWindowPeer;
import sun.lwawt.LWWindowPeer.PeerType;
import sun.lwawt.PlatformComponent;
import sun.lwawt.PlatformDropTarget;
import sun.lwawt.PlatformWindow;

/**
 * AWT for a web page. OpenJDK's LWAWT, written for macOS but not tied to it,
 * does the components; this supplies the windows, the input and the screen.
 */
public final class WasmToolkit extends LWToolkit {
    /** How long to wait for events before looking for changed pixels again. */
    private static final int FRAME_MS = 8, IDLE_MS = 50;

    private static final int BUTTONS = 5, EXTRA_BUTTONS_DOWN = InputEvent.getMaskForButton(4) | InputEvent.getMaskForButton(5);

    private static volatile WasmWindow underMouse;
    private static volatile Point mouse = new Point();

    private final int[] event = new int[WasmDisplay.EVENT_LENGTH];
    private int quietRounds;
    private boolean overMenuBar;
    private int typedModifiers;

    public WasmToolkit() {
        init();
    }

    // ---- the toolkit thread ----

    @Override
    protected void platformInit() {
    }

    @Override
    protected void platformShutdown() {
    }

    @Override
    protected void platformCleanup() {
    }

    @Override
    protected void platformRunMessage() {
        // Often while something changes, rarely when nothing does.
        int wait = quietRounds < 100 ? FRAME_MS : IDLE_MS;
        if (WasmDisplay.nextEvent(WasmDisplay.AWT, event, wait)) {
            quietRounds = 0;
            dispatch(event);
        }
        if (WasmWindow.presentAll() | WasmMenu.presentAll()) quietRounds = 0;
        else quietRounds++;
    }

    private void dispatch(int[] e) {
        if (e[0] == WasmDisplay.SCREEN) {
            ((WasmGraphicsEnvironment) GraphicsEnvironment.getLocalGraphicsEnvironment()).screenChanged(e[2], e[3]);
            return;
        }
        if (e[0] == WasmDisplay.PASTE) {
            ((PageClipboard) getSystemClipboard()).fromPage(WasmDisplay.eventText(WasmDisplay.AWT));
            return;
        }
        if (e[0] == WasmDisplay.MOUSE && !areExtraMouseButtonsEnabled()) {
            // MouseEvent refuses them then.
            if (e[3] > MouseEvent.BUTTON3) return;
            e[6] &= ~EXTRA_BUTTONS_DOWN;
        }
        WasmWindow window = WasmWindow.byId(e[1]);
        long when = System.currentTimeMillis();
        if (window == null) {
            // A menu's, or gone meanwhile.
            Point at = e[0] == WasmDisplay.MOUSE ? WasmMenu.locationOf(e[1]) : null;
            if (at == null) return;
            at.translate(e[4], e[5]);
            mouse = at;
            if (WasmDrag.mouse(e[2], at, e[6])) return;
            WasmMenu.mouse(null, e[2], when, e[3], at, e[6]);
            return;
        }
        LWWindowPeer peer = window.getPeer();
        switch (e[0]) {
            case WasmDisplay.MOUSE -> {
                int id = e[2], x = e[4], y = e[5];
                Point at = window.getLocationOnScreen();
                at.translate(x, y);
                mouse = at;
                if (id == MouseEvent.MOUSE_ENTERED) underMouse = window;
                else if (id == MouseEvent.MOUSE_EXITED && underMouse == window) underMouse = null;
                locks(e[9]);
                if (WasmDrag.mouse(id, at, e[6])) return;
                if (WasmMenu.mouse(window, id, when, e[3], at, e[6])) {
                    // The window is left for its menu bar once, not at every move.
                    if (id == MouseEvent.MOUSE_MOVED && !overMenuBar) peer.notifyMouseEvent(MouseEvent.MOUSE_EXITED, when, 0, x, y, at.x, at.y, e[6], 0, false, null);
                    overMenuBar = id == MouseEvent.MOUSE_MOVED || overMenuBar;
                    return;
                }
                overMenuBar = false;
                if (id == MouseEvent.MOUSE_PRESSED) window.pressed();
                peer.notifyMouseEvent(id, when, e[3], x, y, at.x, at.y, e[6], e[7], e[8] != 0, null);
            }
            case WasmDisplay.WHEEL -> {
                if (WasmMenu.isOpen()) return;
                double rotation = e[5] / 100.0;
                int notches = (int) (rotation < 0 ? Math.floor(rotation) : Math.ceil(rotation));
                Point at = window.getLocationOnScreen();
                peer.notifyMouseWheelEvent(when, e[2], e[3], at.x + e[2], at.y + e[3], e[4],
                    MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, notches, rotation, null);
            }
            case WasmDisplay.KEY -> {
                // What a key types comes next, with that key's modifiers: a text field types nothing for Alt or Ctrl.
                locks(e[7]);
                typedModifiers = e[2] == KeyEvent.KEY_PRESSED ? e[5] : 0;
                if (WasmDrag.key(e[2], e[3], e[5])) return;
                if (WasmMenu.key(e[2], when, e[3], (char) e[4], e[5], e[6])) return;
                peer.notifyKeyEvent(e[2], when, e[5], e[3], (char) e[4], e[6], e[3] == KeyEvent.VK_UNDEFINED ? -1 : e[3]);
            }
            case WasmDisplay.TYPED -> {
                String text = WasmDisplay.eventText(WasmDisplay.AWT);
                if (WasmMenu.key(KeyEvent.KEY_TYPED, when, 0, (char) 0, 0, 0)) return;
                for (int i = 0; i < text.length(); i++) {
                    peer.notifyKeyEvent(KeyEvent.KEY_TYPED, when, typedModifiers, KeyEvent.VK_UNDEFINED, text.charAt(i),
                        KeyEvent.KEY_LOCATION_UNKNOWN, KeyEvent.VK_UNDEFINED);
                }
            }
            case WasmDisplay.FRAME -> {
                WasmMenu.ungrab();
                window.pressed();
                window.requestWindowFocus();
            }
            case WasmDisplay.CLOSE -> window.close();
            case WasmDisplay.RESHAPE -> window.reshape(e[2], e[3], e[4], e[5], false);
            case WasmDisplay.SET_STATE -> window.setWindowState(e[2]);
            case WasmDisplay.LOST -> {
                WasmMenu.ungrab();
                window.lost();
            }
            default -> { }
        }
    }

    static Point mouseLocation() {
        return new Point(mouse);
    }

    static WasmWindow windowUnderMouse() {
        return underMouse;
    }

    @Override
    protected PlatformWindow getPlatformWindowUnderMouse() {
        return underMouse;
    }

    @Override
    public void sync() {
        WasmWindow.presentAll();
        WasmMenu.presentAll();
    }

    @Override
    protected boolean syncNativeQueue(long timeout) {
        return false;
    }

    // ---- the parts of a window ----

    private boolean watchingFocus;

    @Override
    protected PlatformWindow createPlatformWindow(PeerType type) {
        synchronized (this) {
            // Not in the constructor: the manager asks for the toolkit when it is made.
            if (!watchingFocus) {
                watchingFocus = true;
                KeyboardFocusManager.getCurrentKeyboardFocusManager().addPropertyChangeListener("focusOwner",
                    (e) -> focusOwnerChanged((Component) e.getNewValue()));
            }
        }
        return new WasmWindow();
    }

    private boolean textFocused;

    /** Lets a phone show its keyboard where text can be typed. */
    private void focusOwnerChanged(Component owner) {
        boolean text = owner != null && owner.isEnabled() && owner.getInputMethodRequests() != null
            && !(owner instanceof JTextComponent field && !field.isEditable())
            && !(owner instanceof TextComponent area && !area.isEditable());
        synchronized (this) {
            if (text == textFocused) return;
            textFocused = text;
        }
        WasmDisplay.send(WasmDisplay.TEXT_INPUT, 0, text ? 1 : 0, 0, 0, 0, null);
    }

    @Override
    protected PlatformComponent createPlatformComponent() {
        // Components draw into their window; nothing of them is on the page.
        return new PlatformComponent() {
            @Override
            public void initialize(PlatformWindow window) {
            }

            @Override
            public void setBounds(int x, int y, int w, int h) {
            }

            @Override
            public void dispose() {
            }
        };
    }

    @Override
    protected PlatformComponent createLwPlatformComponent() {
        return createPlatformComponent();
    }

    // ---- menus ----

    private WasmMenuPeer menuPeer(MenuComponent target) {
        WasmMenuPeer peer = new WasmMenuPeer(target);
        targetCreatedPeer(target, peer);
        return peer;
    }

    @Override
    public MenuBarPeer createMenuBar(MenuBar target) {
        return menuPeer(target);
    }

    @Override
    public MenuPeer createMenu(Menu target) {
        return menuPeer(target);
    }

    @Override
    public PopupMenuPeer createPopupMenu(PopupMenu target) {
        return menuPeer(target);
    }

    @Override
    public MenuItemPeer createMenuItem(MenuItem target) {
        return menuPeer(target);
    }

    @Override
    public CheckboxMenuItemPeer createCheckboxMenuItem(CheckboxMenuItem target) {
        return menuPeer(target);
    }

    @Override
    protected FileDialogPeer createFileDialogPeer(FileDialog target) {
        return new WasmFileDialogPeer(target);
    }

    // ---- cursor ----

    private final PageCursor cursors = new PageCursor();

    private static final class PageCursor extends LWCursorManager {
        private Cursor shown;

        @Override
        protected Point getCursorPosition() {
            return new Point(mouse);
        }

        @Override
        protected synchronized void setCursor(Cursor cursor) {
            if (cursor == shown) return;
            shown = cursor;
            if (cursor instanceof WasmCursor own && own.show()) return;
            WasmDisplay.send(WasmDisplay.CURSOR, 0, cursor == null || cursor.getType() < 0 ? Cursor.DEFAULT_CURSOR : cursor.getType(), 0, 0, 0, null);
        }
    };

    /** Whatever is under the pointer: a drag has the cursor. */
    static void showCursor(Cursor cursor) {
        ((WasmToolkit) getLWToolkit()).cursors.setCursor(cursor);
    }

    @Override
    public Cursor createCustomCursor(Image cursor, Point hotSpot, String name) {
        return new WasmCursor(cursor, hotSpot, name);
    }

    @Override
    public Dimension getBestCursorSize(int width, int height) {
        return WasmCursor.bestSize(width, height);
    }

    @Override
    public int getMaximumCursorColors() {
        return 1 << 24;
    }

    @Override
    public LWCursorManager getCursorManager() {
        return cursors;
    }

    // ---- clipboard ----

    /** Text goes to the page's clipboard too; what the user pastes comes from it. */
    private static final class PageClipboard extends Clipboard {
        PageClipboard() {
            super("System");
        }

        @Override
        public void setContents(Transferable contents, ClipboardOwner owner) {
            super.setContents(contents, owner);
            if (contents == null || !contents.isDataFlavorSupported(DataFlavor.stringFlavor)) return;
            try {
                WasmDisplay.send(WasmDisplay.CLIPBOARD, 0, 0, 0, 0, 0,
                    (String) contents.getTransferData(DataFlavor.stringFlavor));
            } catch (Exception e) {
                // Then it is on this side's clipboard only.
            }
        }

        void fromPage(String text) {
            try {
                if (contents != null && contents.isDataFlavorSupported(DataFlavor.stringFlavor)
                    && text.equals(contents.getTransferData(DataFlavor.stringFlavor))) return;
            } catch (Exception e) {
                // Replaced below.
            }
            super.setContents(new StringSelection(text), null);
        }
    }

    @Override
    public Clipboard createPlatformClipboard() {
        return new PageClipboard();
    }

    @Override
    public DataTransferer getDataTransferer() {
        return WasmDataTransferer.INSTANCE;
    }

    // ---- the screen ----

    /** The page tells of five: the last two are back and forward. */
    @Override
    public int getNumberOfButtons() {
        return BUTTONS;
    }

    /** As XToolkit answers where a mouse has them. */
    @Override
    public boolean areExtraMouseButtonsEnabled() {
        return Boolean.parseBoolean(System.getProperty("sun.awt.enableExtraMouseButtons", "true"));
    }

    @Override
    public int getScreenResolution() {
        return 96;
    }

    @Override
    public Insets getScreenInsets(GraphicsConfiguration config) {
        return new Insets(0, 0, 0, 0);
    }

    @Override
    public void beep() {
        WasmDisplay.send(WasmDisplay.BEEP, 0, 0, 0, 0, 0, null);
    }

    @Override
    protected RenderingHints getDesktopAAHints() {
        return new RenderingHints(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    /** For AWT's own components; Swing's have the colours of their look and feel. */
    @Override
    protected void loadSystemColors(int[] colors) {
        colors[SystemColor.TEXT] = 0xffffffff;
        colors[SystemColor.TEXT_HIGHLIGHT] = 0xffb8cfe5;
        colors[SystemColor.TEXT_HIGHLIGHT_TEXT] = 0xff000000;
        colors[SystemColor.CONTROL] = 0xffeeeeee;
        colors[SystemColor.MENU] = 0xffeeeeee;
    }

    @Override
    protected void initializeDesktopProperties() {
        desktopProperties.put("DnD.Autoscroll.initialDelay", 50);
        desktopProperties.put("DnD.Autoscroll.interval", 50);
        desktopProperties.put("DnD.Autoscroll.cursorHysteresis", 5);
        desktopProperties.put("awt.multiClickInterval", 500);
        desktopProperties.put("awt.mouse.numButtons", BUTTONS);
        desktopProperties.put(DESKTOPFONTHINTS, getDesktopAAHints());
    }

    @Override
    protected Object lazilyLoadDesktopProperty(String name) {
        if (name.startsWith("DnD.Cursor.")) {
            try {
                return Cursor.getSystemCustomCursor(name.substring("DnD.Cursor.".length()) + ".32x32");
            } catch (AWTException e) {
                return null;
            }
        }
        return super.lazilyLoadDesktopProperty(name);
    }

    @Override
    public boolean isFrameStateSupported(int state) {
        return state == Frame.NORMAL || state == Frame.ICONIFIED || state == Frame.MAXIMIZED_BOTH;
    }

    // ---- the keys that lock ----

    private volatile int locks;

    private void locks(int told) {
        if ((told & 8) != 0) locks = told;
    }

    /** As the page last said it, with a key or the mouse. */
    @Override
    public boolean getLockingKeyState(int key) {
        int bit = switch (key) {
            case KeyEvent.VK_CAPS_LOCK -> 1;
            case KeyEvent.VK_NUM_LOCK -> 2;
            case KeyEvent.VK_SCROLL_LOCK -> 4;
            case KeyEvent.VK_KANA_LOCK -> 0;
            default -> throw new IllegalArgumentException("invalid key for Toolkit.getLockingKeyState");
        };
        return (locks & bit) != 0;
    }

    @Override
    public InputMethodDescriptor getInputMethodAdapterDescriptor() {
        return new WasmInputMethod.Descriptor();
    }

    @Override
    public boolean isModalityTypeSupported(Dialog.ModalityType type) {
        return true;
    }

    @Override
    public boolean isModalExclusionTypeSupported(Dialog.ModalExclusionType type) {
        return type == null || type == Dialog.ModalExclusionType.NO_EXCLUDE;
    }

    @Override
    public boolean isWindowOpacitySupported() {
        return true;
    }

    @Override
    public boolean isWindowTranslucencySupported() {
        return true;
    }

    @Override
    public boolean isWindowShapingSupported() {
        return true;
    }

    @Override
    public Map<TextAttribute, ?> mapInputMethodHighlight(InputMethodHighlight highlight) {
        return Map.of();
    }

    @Override
    public FontPeer getFontPeer(String name, int style) {
        return new WasmFontPeer(name, style);
    }

    // ---- what a page does not have ----

    @Override
    public boolean isTraySupported() {
        return false;
    }

    @Override
    public TrayIconPeer createTrayIcon(TrayIcon target) {
        throw new HeadlessException("no system tray");
    }

    @Override
    public SystemTrayPeer createSystemTray(SystemTray target) {
        // SystemTray.isSupported asks for one first.
        return null;
    }

    @Override
    public DesktopPeer createDesktopPeer(Desktop target) {
        throw new UnsupportedOperationException("no desktop");
    }

    @Override
    public TaskbarPeer createTaskbarPeer(Taskbar target) {
        throw new UnsupportedOperationException("no task bar");
    }

    @Override
    protected PlatformDropTarget createDropTarget(DropTarget target, Component component, LWComponentPeer<?, ?> peer) {
        // WasmDrag finds the targets by itself.
        return () -> { };
    }

    @Override
    public DragSourceContextPeer createDragSourceContextPeer(DragGestureEvent event) {
        return new WasmDrag(event);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends DragGestureRecognizer> T createDragGestureRecognizer(Class<T> recognizer, DragSource source,
            Component component, int actions, DragGestureListener listener) {
        return MouseDragGestureRecognizer.class.equals(recognizer) ? (T) new WasmDrag.Recognizer(source, component, actions, listener) : null;
    }
}
