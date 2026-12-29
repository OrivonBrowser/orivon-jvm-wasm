/*
 * browser-jvm: AWT for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */
package sun.awt.wasm;

import java.awt.CheckboxMenuItem;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Event;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Menu;
import java.awt.MenuBar;
import java.awt.MenuComponent;
import java.awt.MenuItem;
import java.awt.MenuShortcut;
import java.awt.Point;
import java.awt.PopupMenu;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.ItemEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;

import sun.awt.AWTAccessor;
import sun.awt.SunToolkit;
import sun.lwawt.LWToolkit;
import sun.lwawt.LWWindowPeer;

/**
 * A menu bar, or a menu that is open. Drawn by Swing's components as LWAWT
 * draws AWT's others, but none of them is ever in a window of the program: it
 * would see their windows, their events and the focus moving, which AWT's
 * menus never show it. While one is open it has the mouse and the keyboard, by
 * the rules of X11's (sun.awt.X11.XBaseMenuWindow).
 *
 * The event thread does everything, but for what mouse() and key() say; the
 * tree lock guards the components.
 */
final class WasmMenu {
    /** As far as the pointer moves in a click. */
    private static final int SMUDGE = 4;

    /** The bar or popup that has the input, or null. */
    private static volatile WasmMenu grabbing;

    /** Whether the last key pressed was a menu's: the text it types is then nobody's. */
    private static boolean keyTaken; // the toolkit thread's

    /** The menus that are open, a menu before what it opened. Also its lock. */
    private static final List<WasmMenu> open = new ArrayList<>();

    private final MenuComponent target;
    private final WasmMenu parent;
    private final Component origin;
    private final WasmWindow window; // the bar's, or the one an open menu belongs to
    private final int id;            // an open menu's window on the page; 0 for a bar

    private Container holder;
    private JComponent view;
    private final List<MenuItem> items = new ArrayList<>();
    private MenuItem selected;
    private WasmMenu child;
    private boolean childByHover;
    private Rectangle bounds = new Rectangle(); // a bar's are its window's, others the screen's

    // The state of a grab.
    private Point grabPoint;
    private boolean moved;
    private MenuItem pressedOpen;

    private final AtomicBoolean stale = new AtomicBoolean(), unpainted = new AtomicBoolean();

    /** An open menu's pixels, and whether the page has them. */
    private final Object pixelLock = new Object();
    private int[] pixels;
    private int width, height;
    private boolean dirty;

    private WasmMenu(MenuComponent target, WasmMenu parent, Component origin, WasmWindow window, int id) {
        this.target = target;
        this.parent = parent;
        this.origin = origin;
        this.window = window;
        this.id = id;
        build();
    }

    // ---- what is shown ----

    private boolean isBar() {
        return target instanceof MenuBar;
    }

    private void onEventThread(Runnable task) {
        SunToolkit.executeOnEventHandlerThread(origin, () -> {
            synchronized (origin.getTreeLock()) {
                task.run();
            }
        });
    }

    private static String label(MenuItem item) {
        String label = AWTAccessor.getMenuItemAccessor().getLabel(item);
        return label == null ? "" : label;
    }

    private static boolean selectable(MenuItem item) {
        return item != null && !label(item).equals("-") && AWTAccessor.getMenuItemAccessor().isItemEnabled(item);
    }

    private void build() {
        synchronized (origin.getTreeLock()) {
            items.clear();
            if (target instanceof MenuBar bar) {
                Menu help = bar.getHelpMenu();
                for (int i = 0; i < bar.getMenuCount(); i++) if (bar.getMenu(i) != help) items.add(bar.getMenu(i));
                if (help != null) items.add(help);
            } else {
                Menu menu = (Menu) target;
                for (int i = 0; i < menu.getItemCount(); i++) items.add(menu.getItem(i));
            }
            withoutListeners(() -> {
                view = isBar() ? new JMenuBar() : new JPopupMenu();
                for (MenuItem item : items) view.add(viewOf(item));
                // Swing paints only what has a peer.
                holder = new Container() {
                    @Override
                    public boolean isLightweight() {
                        return false;
                    }
                };
                holder.add(view);
                holder.addNotify();
            });
        }
    }

    private JComponent viewOf(MenuItem item) {
        String label = label(item);
        if (label.equals("-") && !isBar()) return new JPopupMenu.Separator();
        JMenuItem shown;
        if (item instanceof Menu) shown = new JMenu(label);
        else if (item instanceof CheckboxMenuItem) shown = new JCheckBoxMenuItem(label);
        else shown = new JMenuItem(label);
        MenuShortcut shortcut = item.getShortcut();
        // X11 shows them in the menus of a bar alone: in a popup they do nothing.
        if (shortcut != null && !(item instanceof Menu) && root().isBar()) {
            int modifiers = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()
                | (shortcut.usesShiftModifier() ? InputEvent.SHIFT_DOWN_MASK : 0);
            shown.setAccelerator(KeyStroke.getKeyStroke(shortcut.getKey(), modifiers));
        }
        Font font = AWTAccessor.getMenuComponentAccessor().getFont_NoClientCode(item);
        if (font != null) shown.setFont(font);
        return shown;
    }

    /** What the program hears of all events, it does not hear of these components'. */
    private static void withoutListeners(Runnable task) {
        Toolkit toolkit = Toolkit.getDefaultToolkit();
        synchronized (toolkit) {
            try {
                Field field = Toolkit.class.getDeclaredField("eventListener");
                field.setAccessible(true);
                AWTEventListener listener = (AWTEventListener) field.get(toolkit);
                field.set(toolkit, null);
                try {
                    task.run();
                } finally {
                    field.set(toolkit, listener);
                }
            } catch (ReflectiveOperationException e) {
                throw new InternalError(e);
            }
        }
    }

    /** setBounds() would post an event, which a program may hear. */
    private static void put(Component c, int x, int y, int width, int height) {
        AWTAccessor.getComponentAccessor().setLocation(c, x, y);
        AWTAccessor.getComponentAccessor().setSize(c, width, height);
    }

    private Component viewAt(int index) {
        return view.getComponent(index);
    }

    /** As the menus are now: what may change without a new layout. */
    private void updateStates() {
        for (int i = 0; i < items.size(); i++) {
            MenuItem item = items.get(i);
            if (!(viewAt(i) instanceof JMenuItem shown)) continue;
            shown.setEnabled(AWTAccessor.getMenuItemAccessor().isItemEnabled(item) && (!isBar() || origin.isEnabled()));
            if (item instanceof CheckboxMenuItem box) shown.setSelected(AWTAccessor.getCheckboxMenuItemAccessor().getState(box));
            boolean on = item == selected;
            if (item instanceof Menu) shown.getModel().setSelected(on);
            shown.getModel().setArmed(on);
        }
    }

    private void print(Graphics g) {
        synchronized (origin.getTreeLock()) {
            updateStates();
            view.print(g);
        }
    }

    private WasmMenu root() {
        WasmMenu m = this;
        while (m.parent != null) m = m.parent;
        return m;
    }

    private WasmMenu leaf() {
        WasmMenu m = this;
        while (m.child != null) m = m.child;
        return m;
    }

    // ---- a bar ----

    static WasmMenu bar(MenuBar target, Component frame, WasmWindow window) {
        return new WasmMenu(target, null, frame, window, 0);
    }

    /** How high the bar is, however wide. */
    int barHeight() {
        synchronized (origin.getTreeLock()) {
            int height = 0;
            for (Component c : view.getComponents()) height = Math.max(height, c.getPreferredSize().height);
            return height + view.getInsets().top + view.getInsets().bottom;
        }
    }

    /** Where it is in its window. Menus that find no room are not shown, as on X11, and the help menu is at the right. */
    void layoutBar(int x, int y, int barWidth) {
        synchronized (origin.getTreeLock()) {
            bounds = new Rectangle(x, y, Math.max(barWidth, 0), barHeight());
            put(holder, 0, 0, bounds.width, bounds.height);
            put(view, 0, 0, bounds.width, bounds.height);
            int at = view.getInsets().left, top = view.getInsets().top, right = bounds.width - view.getInsets().right;
            boolean help = ((MenuBar) target).getHelpMenu() != null, room = true;
            for (int i = 0; i < items.size(); i++) {
                Dimension size = viewAt(i).getPreferredSize();
                room &= i == 0 || at + size.width <= right;
                if (!room) {
                    put(viewAt(i), 0, 0, 0, 0);
                    continue;
                }
                if (help && i == items.size() - 1) at = Math.max(at, right - size.width);
                put(viewAt(i), at, top, size.width, bounds.height - top - view.getInsets().bottom);
                at += size.width;
            }
        }
    }

    boolean isOf(MenuBar bar) {
        return target == bar;
    }

    Rectangle barBounds() {
        return bounds;
    }

    /** The window under the bar was drawn anew. */
    void repaint() {
        if (unpainted.compareAndSet(false, true)) onEventThread(this::paint);
    }

    private void paint() {
        unpainted.set(false);
        if (isBar()) {
            if (window.menuBar() != this) return;
            Graphics g = window.getPeer().getOnscreenGraphics();
            if (g == null) return;
            try {
                Rectangle r = bounds;
                g.clipRect(r.x, r.y, r.width, r.height);
                g.translate(r.x, r.y);
                print(g);
            } finally {
                g.dispose();
            }
            return;
        }
        double scale = window.getGraphicsDevice().getDefaultConfiguration().getDefaultTransform().getScaleX();
        int w = WasmDisplay.pixels(bounds.width, scale), h = WasmDisplay.pixels(bounds.height, scale);
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.scale(scale, scale);
        print(g);
        g.dispose();
        synchronized (pixelLock) {
            pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
            width = w;
            height = h;
            dirty = true;
        }
        WasmDisplay.wake(WasmDisplay.AWT);
    }

    /** Shows every open menu whose pixels changed. True if there were any. */
    static boolean presentAll() {
        WasmMenu[] all;
        synchronized (open) {
            if (open.isEmpty()) return false;
            all = open.toArray(new WasmMenu[0]);
        }
        boolean any = false;
        for (WasmMenu m : all) {
            synchronized (m.pixelLock) {
                if (!m.dirty) continue;
                any = true;
                if (WasmDisplay.present(m.id, m.pixels, m.width, m.height, true)) m.dirty = false;
            }
        }
        return any;
    }

    // ---- an open menu ----

    /** PopupMenu.show. */
    static void show(Menu target, Component origin, int x, int y) {
        Runnable task = () -> {
            LWWindowPeer peer = (LWWindowPeer) LWToolkit.targetToPeer(SunToolkit.getContainingWindow(origin));
            if (peer == null || !origin.isShowing()) return;
            if (grabbing != null) release(grabbing);
            Point at = origin.getLocationOnScreen();
            at.translate(x, y);
            WasmMenu menu = open(target, null, origin, (WasmWindow) peer.getPlatformWindow(), new Rectangle(at));
            menu.grab();
        };
        if (java.awt.EventQueue.isDispatchThread()) task.run();
        else SunToolkit.executeOnEventHandlerThread(origin, task);
    }

    /** Beside an item, or the point where a popup was asked for: right of it if there is room, below it from a bar. */
    private static WasmMenu open(Menu target, WasmMenu parent, Component origin, WasmWindow window, Rectangle beside) {
        WasmMenu menu = new WasmMenu(target, parent, origin, window, WasmWindow.nextId());
        WasmDisplay.send(WasmDisplay.CREATE, menu.id, 0, window.id, 0, 0, null);
        menu.place(beside);
        synchronized (open) {
            open.add(menu);
        }
        menu.paint();
        WasmDisplay.send(WasmDisplay.SHOW, menu.id, 1, 0, 0, 0, null);
        return menu;
    }

    private void place(Rectangle beside) {
        synchronized (origin.getTreeLock()) {
            Dimension size = view.getPreferredSize();
            Rectangle screen = window.getGraphicsDevice().getDefaultConfiguration().getBounds();
            int w = Math.min(size.width, screen.width), h = Math.min(size.height, screen.height);
            int endX = screen.x + screen.width - w, endY = screen.y + screen.height - h;
            int right = beside.x + beside.width, below = beside.y + beside.height;
            Point at;
            if (parent != null && parent.isBar() && below <= endY) at = new Point(beside.x, below);
            else if (parent != null && parent.isBar() && beside.y - h >= screen.y) at = new Point(beside.x, beside.y - h);
            else if (right <= endX) at = new Point(right, beside.y);
            else if (beside.x - w >= screen.x) at = new Point(beside.x - w, beside.y);
            else at = new Point(screen.x, screen.y);
            bounds = new Rectangle(Math.max(Math.min(at.x, endX), screen.x), Math.max(Math.min(at.y, endY), screen.y), w, h);
            put(holder, 0, 0, w, h);
            put(view, 0, 0, w, h);
            Insets edge = view.getInsets();
            int y = edge.top;
            for (Component c : view.getComponents()) {
                int height = c.getPreferredSize().height;
                put(c, edge.left, y, w - edge.left - edge.right, height);
                y += height;
            }
        }
        WasmDisplay.send(WasmDisplay.BOUNDS, id, bounds.x, bounds.y, bounds.width, bounds.height, null);
    }

    private void close() {
        if (child != null) child.close();
        child = null;
        synchronized (open) {
            open.remove(this);
        }
        WasmDisplay.send(WasmDisplay.DISPOSE, id, 0, 0, 0, 0, null);
    }

    /** Where a window of an open menu is; null if it is none. */
    static Point locationOf(int id) {
        synchronized (open) {
            for (WasmMenu m : open) if (m.id == id) return m.bounds.getLocation();
        }
        return null;
    }

    // ---- changes the program makes ----

    private static MenuComponent rootOf(MenuComponent c) {
        while (AWTAccessor.getMenuComponentAccessor().getParent(c) instanceof MenuComponent up) c = up;
        return c;
    }

    /** The program changed something of this bar, menu or item. */
    static void changed(MenuComponent target) {
        MenuComponent root = rootOf(target);
        if (root instanceof MenuBar bar) {
            WasmMenu shown = WasmWindow.barOf(bar);
            if (shown == null) return;
            // At once, for pack() may be next, where it is the bar itself; one that is open is made anew below.
            if (target == bar || AWTAccessor.getMenuComponentAccessor().getParent(target) == bar) shown.rebuildBar();
        }
        WasmMenu grab = grabbing;
        if (grab != null && grab.target == root && grab.stale.compareAndSet(false, true)) grab.onEventThread(grab::rebuildOpen);
    }

    private void rebuildBar() {
        build();
        layoutBar(bounds.x, bounds.y, bounds.width);
        window.menuBarChanged();
        repaint();
    }

    private void rebuildOpen() {
        stale.set(false);
        if (grabbing != this) return;
        // A menu that the program took out is closed with all it opened.
        for (WasmMenu m = this; m != null; m = m.child) {
            if (m.id != 0) m.build();
            if (!m.items.contains(m.selected) || !selectable(m.selected)) m.select(null, false, false);
            if (m.id == 0) continue;
            m.place(new Rectangle(m.bounds.getLocation()));
            m.paint();
        }
    }

    /** The program is done with it, on whatever thread. */
    static void disposed(MenuComponent target) {
        WasmMenu grab = grabbing;
        if (grab != null && grab.target == target) grab.onEventThread(() -> release(grab));
    }

    /** The window is hidden or gone, and what is open belongs to it. */
    static void windowGone(WasmWindow window) {
        WasmMenu grab = grabbing;
        if (grab != null && grab.window == window) grab.onEventThread(() -> release(grab));
    }

    // ---- the mouse and the keyboard ----

    /**
     * A mouse event of the page, on the toolkit thread. True if it is not the window's: a menu has it, or the bar.
     * `under`: the window the page named, null if that is an open menu's.
     */
    static boolean mouse(WasmWindow under, int id, long when, int button, Point at, int modifiers) {
        WasmMenu grab = grabbing;
        if (grab == null) {
            WasmMenu bar = under == null ? null : under.menuBar();
            if (bar == null) return under == null;
            if (id != MouseEvent.MOUSE_PRESSED && id != MouseEvent.MOUSE_MOVED) return false;
            Point inWindow = new Point(at.x - under.getLocationOnScreen().x, at.y - under.getLocationOnScreen().y);
            if (!bar.bounds.contains(inWindow)) return false;
            if (id == MouseEvent.MOUSE_MOVED) return true;
            under.pressed();
            if (under.getPeer().getBlocker() != null || button != MouseEvent.BUTTON1 && button != MouseEvent.BUTTON3) return true;
            // From here on, so that the release is the menu's too.
            grabbing = grab = bar;
        } else if (id == MouseEvent.MOUSE_ENTERED || id == MouseEvent.MOUSE_EXITED) return under == null;
        WasmMenu menu = grab;
        menu.onEventThread(() -> {
            if (grabbing == menu) menu.mouse(id, when, button, at, modifiers);
        });
        return true;
    }

    /** A key's event of the page, on the toolkit thread; id KEY_TYPED for text. True if a menu took it. */
    static boolean key(int id, long when, int code, char character, int modifiers, int location) {
        WasmMenu menu = grabbing;
        if (id == KeyEvent.KEY_PRESSED) keyTaken = menu != null;
        if (id == KeyEvent.KEY_TYPED) return keyTaken;
        if (menu == null) return false;
        if (id == KeyEvent.KEY_PRESSED) menu.onEventThread(() -> {
            if (grabbing == menu) menu.key(new KeyEvent(menu.origin, id, when, modifiers, code, character, location));
        });
        return true;
    }

    /** F10 in a window with a bar. */
    void takeKeyboard() {
        if (!origin.isEnabled() || grabbing != null) return;
        grab();
        select(next(null, 1), true, false);
    }

    private void grab() {
        grabbing = this;
        grabPoint = WasmToolkit.mouseLocation();
        moved = false;
        pressedOpen = null;
    }

    static boolean isOpen() {
        return grabbing != null;
    }

    /** Closes whatever is open. */
    static void ungrab() {
        WasmMenu grab = grabbing;
        if (grab != null) grab.onEventThread(() -> release(grab));
    }

    private static void release(WasmMenu root) {
        if (grabbing != root) return;
        grabbing = null;
        root.grabPoint = null;
        root.pressedOpen = null;
        if (root.isBar()) root.select(null, false, false);
        else root.close();
    }

    /** Marks an item, and opens it if it is a menu and `show` says so. Any other menu opened from here is closed. */
    private void select(MenuItem item, boolean show, boolean hover) {
        boolean opens = show && item instanceof Menu m && m.getItemCount() > 0;
        if (child != null && !(opens && child.target == item)) {
            child.close();
            child = null;
        }
        if (selected != item) {
            selected = item;
            if (isBar()) repaint();
            else paint();
        }
        if (!opens || child != null) return;
        childByHover = hover;
        Rectangle beside = viewAt(items.indexOf(item)).getBounds();
        Point at = screenLocation();
        beside.translate(at.x, at.y);
        child = open((Menu) item, this, origin, window, beside);
        // As on X11, except under the pointer, which will choose for itself.
        if (!hover) child.select(child.next(null, 1), false, false);
    }

    private Point screenLocation() {
        Point at = bounds.getLocation();
        if (isBar()) at.translate(window.getLocationOnScreen().x, window.getLocationOnScreen().y);
        return at;
    }

    private MenuItem itemAt(Point p) {
        Point at = screenLocation();
        for (int i = 0; i < items.size(); i++) {
            Component c = viewAt(i);
            if (c.getBounds().contains(p.x - at.x, p.y - at.y)) return items.get(i);
        }
        return null;
    }

    private boolean contains(Point p) {
        return new Rectangle(screenLocation(), bounds.getSize()).contains(p);
    }

    private void mouse(int id, long when, int button, Point at, int modifiers) {
        // The topmost first.
        WasmMenu menu = leaf();
        while (menu != null && !menu.contains(at)) menu = menu.parent;
        MenuItem item = menu == null ? null : menu.itemAt(at);
        if (grabPoint == null || Math.abs(at.x - grabPoint.x) > SMUDGE || Math.abs(at.y - grabPoint.y) > SMUDGE) moved = true;
        boolean usable = selectable(item);
        switch (id) {
            case MouseEvent.MOUSE_PRESSED -> {
                if (button == MouseEvent.BUTTON2) return;
                pressedOpen = null;
                if (menu == null || isBar() && !origin.isEnabled()) {
                    release(this);
                    return;
                }
                grab();
                if (usable && menu.child != null && menu.child.target == item && (menu.isBar() || !menu.childByHover)) pressedOpen = item;
                menu.select(usable ? item : null, usable, false);
            }
            case MouseEvent.MOUSE_RELEASED -> {
                if (button == MouseEvent.BUTTON2) return;
                MenuItem before = pressedOpen;
                pressedOpen = null;
                if (!usable) {
                    if (moved || menu != null && menu.isBar()) release(this);
                } else if (!(item instanceof Menu)) {
                    choose(item, when, new MouseEvent(origin, id, when, modifiers, 0, 0, 1, false, button));
                    release(this);
                } else if (before == item) {
                    if (menu.isBar()) release(this);
                    else menu.select(item, false, false);
                }
            }
            case MouseEvent.MOUSE_DRAGGED -> {
                if (menu == null) leaf().select(null, false, false);
                else menu.select(usable ? item : null, usable, false);
            }
            // X11's follow the pointer only while a button is down. People expect these to, as Swing's do.
            case MouseEvent.MOUSE_MOVED -> {
                if (usable && item != menu.selected) menu.select(item, true, true);
            }
            default -> { }
        }
    }

    /** The selectable item after (step 1) or before (-1) this one, around the end; null if there is none. */
    private MenuItem next(MenuItem from, int step) {
        int count = items.size(), at = items.indexOf(from);
        if (at < 0 && step < 0) at = count;
        for (int i = 0; i < count; i++) {
            at = Math.floorMod(at + step, count);
            if (selectable(items.get(at)) && viewAt(at).getWidth() > 0) return items.get(at);
        }
        return null;
    }

    private void key(KeyEvent e) {
        WasmMenu menu = leaf(), up = menu.parent;
        boolean below = up != null && up.isBar();
        switch (e.getKeyCode()) {
            case KeyEvent.VK_UP, KeyEvent.VK_KP_UP -> {
                if (!menu.isBar()) menu.select(menu.next(menu.selected, -1), false, false);
            }
            case KeyEvent.VK_DOWN, KeyEvent.VK_KP_DOWN -> {
                if (menu.isBar()) menu.select(menu.selected, true, false);
                else menu.select(menu.next(menu.selected, 1), false, false);
            }
            case KeyEvent.VK_LEFT, KeyEvent.VK_KP_LEFT -> {
                if (menu.isBar() || below) select(next(selected, -1), below, false);
                else if (up != null) up.select(up.selected, false, false);
            }
            case KeyEvent.VK_RIGHT, KeyEvent.VK_KP_RIGHT -> {
                if (menu.isBar()) select(next(selected, 1), false, false);
                else if (menu.selected instanceof Menu) menu.select(menu.selected, true, false);
                else if (isBar()) select(next(selected, 1), true, false);
            }
            case KeyEvent.VK_SPACE, KeyEvent.VK_ENTER -> {
                if (menu.selected instanceof Menu) menu.select(menu.selected, true, false);
                else if (menu.selected != null) {
                    choose(menu.selected, e.getWhen(), e);
                    release(this);
                }
            }
            case KeyEvent.VK_ESCAPE -> {
                if (up == null || below) release(this);
                else up.select(up.selected, false, false);
            }
            case KeyEvent.VK_F10 -> release(this);
            default -> { }
        }
    }

    @SuppressWarnings("deprecation")
    private static void choose(MenuItem item, long when, InputEvent by) {
        if (item instanceof CheckboxMenuItem box) {
            boolean state = !box.getState();
            box.setState(state);
            LWToolkit.postEvent(new ItemEvent(box, ItemEvent.ITEM_STATE_CHANGED, label(box),
                state ? ItemEvent.SELECTED : ItemEvent.DESELECTED));
        } else {
            LWToolkit.postEvent(new ActionEvent(item, ActionEvent.ACTION_PERFORMED,
                AWTAccessor.getMenuItemAccessor().getActionCommandImpl(item), when, by.getModifiers()));
        }
    }
}
