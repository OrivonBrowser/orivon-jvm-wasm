#!/usr/bin/env python3
"""Puts AWT for the page into an OpenJDK source tree.

Copies java.desktop/ from here to src/java.desktop, and with it OpenJDK's
own LWAWT: it lies among the macOS sources, but only a few places in it
refer to macOS. Those are replaced in the copy. The fonts, and what maps
Java's logical fonts to them, go to where the build picks them up.

usage: install.py <jdk source tree> <directory with the DejaVu .ttf files>
"""

import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))

REPLACE = {
    "LWToolkit.java": [
        ("protected final Object lazilyLoadDesktopProperty", "protected Object lazilyLoadDesktopProperty"),
        # There is neither here.
        ("isDesktopSupported() {\n        return true;", "isDesktopSupported() {\n        return false;"),
        ("isTaskbarSupported() {\n        return true;", "isTaskbarSupported() {\n        return false;"),
    ],
    "LWWindowPeer.java": [
        # A release whose press an open menu took is the component's under the pointer, as on X11.
        ("                targetPeer = mouseDownTarget[targetIdx];\n",
         "                if (mouseDownTarget[targetIdx] != null || id != MouseEvent.MOUSE_RELEASED) targetPeer = mouseDownTarget[targetIdx];\n"),
        ("((CGraphicsDevice) config.getDevice())\n                .getScreenInsets();",
         "java.awt.Toolkit.getDefaultToolkit()\n                .getScreenInsets(config);"),
        ("import sun.awt.CGraphicsDevice;\n", ""),
        ("Lucida Grande", "Dialog"),
        # AWT's menu bar is in the window, inside its insets.
        ("    @Override\n    public void setMenuBar(MenuBar mb) {", """    @Override
    final Region cutMenu(Region r) {
        Rectangle menu = platformWindow == null ? null : platformWindow.getMenuBounds();
        return menu == null ? r : r.getDifference(Region.getInstance(menu));
    }

    @Override
    final void repaintMenu() {
        platformWindow.repaintMenu();
    }

    @Override
    public void setMenuBar(MenuBar mb) {"""),
    ],
    "LWContainerPeer.java": [
        ("        boolean aboveFound = above == null;\n", "        r = cutMenu(r);\n        boolean aboveFound = above == null;\n"),
        ("        repaintChildren(toPaint);\n    }\n", """        repaintChildren(toPaint);
        repaintMenu();
    }

    Region cutMenu(Region r) {
        return r;
    }

    void repaintMenu() {
    }
"""),
    ],
    "LWListPeer.java": [
        # As X11's: in multiple mode a click or the space bar changes its own row alone, and the arrows move without selecting;
        # in single mode a click on the selected row is told too, and the row that is no longer selected is not.
        ("                        if (wasSelected != source.isSelectedIndex(i)) {",
         "                        if (wasSelected != source.isSelectedIndex(i) && (!wasSelected || source.getSelectionMode() == MULTIPLE_INTERVAL_SELECTION)) {"),
        ("            @Override\n            public boolean hasFocus() {", """            private boolean multiple() {
                return getSelectionMode() == MULTIPLE_INTERVAL_SELECTION;
            }

            /** What Swing does with Ctrl held is what AWT does without. */
            private MouseEvent toggling(MouseEvent e) {
                int ctrl = java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
                if (!multiple() || (e.getModifiersEx() & (ctrl | MouseEvent.SHIFT_DOWN_MASK)) != 0) return e;
                return new MouseEvent(this, e.getID(), e.getWhen(), e.getModifiersEx() | ctrl, e.getX(), e.getY(),
                    e.getXOnScreen(), e.getYOnScreen(), e.getClickCount(), e.isPopupTrigger(), e.getButton());
            }

            @Override
            protected void processMouseMotionEvent(MouseEvent e) {
                super.processMouseMotionEvent(toggling(e));
            }

            @Override
            protected boolean processKeyBinding(javax.swing.KeyStroke ks, KeyEvent e, int condition, boolean pressed) {
                if (multiple() && e.getID() == KeyEvent.KEY_PRESSED && e.getModifiersEx() == 0) {
                    switch (e.getKeyCode()) {
                        case KeyEvent.VK_UP, KeyEvent.VK_DOWN, KeyEvent.VK_KP_UP, KeyEvent.VK_KP_DOWN, KeyEvent.VK_PAGE_UP,
                             KeyEvent.VK_PAGE_DOWN, KeyEvent.VK_HOME, KeyEvent.VK_END, KeyEvent.VK_SPACE ->
                            ks = javax.swing.KeyStroke.getKeyStroke(e.getKeyCode(),
                                java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx());
                        default -> { }
                    }
                }
                return super.processKeyBinding(ks, e, condition, pressed);
            }

            @Override
            public boolean hasFocus() {"""),
        ("                super.processMouseEvent(e);\n                if (e.getID()", """                boolean release = e.getID() == MouseEvent.MOUSE_RELEASED && e.getButton() == MouseEvent.BUTTON1;
                int told = itemEvents;
                // The second click of two is an ActionEvent alone.
                if (release && e.getClickCount() > 0 && e.getClickCount() % 2 == 0) setSkipStateChangedEvent(true);
                try {
                    super.processMouseEvent(toggling(e));
                } finally {
                    if (release) setSkipStateChangedEvent(false);
                }
                int row = release && !multiple() && e.getClickCount() % 2 == 1 && told == itemEvents ? locationToIndex(e.getPoint()) : -1;
                if (row >= 0 && isSelectedIndex(row) && getCellBounds(row, row).contains(e.getPoint())) {
                    LWListPeer.this.postEvent(new ItemEvent(getTarget(), ITEM_STATE_CHANGED, row, SELECTED));
                }
                if (e.getID()"""),
        ("                            LWListPeer.this.postEvent(new ItemEvent(getTarget(),\n", "                            itemEvents++;\n                            LWListPeer.this.postEvent(new ItemEvent(getTarget(),\n"),
        ("        private int[] oldSelectedIndices = new int[0];\n", "        private int[] oldSelectedIndices = new int[0];\n        private int itemEvents;\n"),
    ],
    "LWChoicePeer.java": [
        # As X11's and Windows': an arrow selects, whether the list is open or not. Swing's opens it first.
        ("        @Override\n        public boolean hasFocus() {", """        @Override
        protected boolean processKeyBinding(javax.swing.KeyStroke ks, java.awt.event.KeyEvent e, int condition, boolean pressed) {
            int step = switch (e.getKeyCode()) {
                case java.awt.event.KeyEvent.VK_DOWN, java.awt.event.KeyEvent.VK_KP_DOWN -> 1;
                case java.awt.event.KeyEvent.VK_UP, java.awt.event.KeyEvent.VK_KP_UP -> -1;
                default -> 0;
            };
            if (step == 0 || e.getModifiersEx() != 0 || isPopupVisible()) return super.processKeyBinding(ks, e, condition, pressed);
            // Around the end, as X11's.
            if (pressed && getItemCount() > 1) setSelectedIndex(Math.floorMod(getSelectedIndex() + step, getItemCount()));
            return true;
        }

        @Override
        public boolean hasFocus() {"""),
    ],
    "LWScrollPanePeer.java": [
        # The scroll bars and the program's Adjustables are kept equal, and the bars count in the insets, as X11's do: then
        # java.awt.ScrollPane does the wheel itself, and the program hears of what is dragged.
        ("            if (getTarget().isWheelScrollingEnabled() && wheelEvent.isConsumed()) {\n                sendEventToDelegate(wheelEvent);\n            }\n", ""),
        ("            MouseWheelEvent wheelEvent = (MouseWheelEvent) e;\n            //java.awt.ScrollPane consumes the event\n            // in case isWheelScrollingEnabled() is true,\n            // forcibly send the consumed event to the delegate\n",
         "            // java.awt.ScrollPane has scrolled already.\n"),
        ("""                                       true, true);
                }
""", """                                       true, true);
                    final Point at;
                    synchronized (getDelegateLock()) {
                        at = getDelegate().getViewport().getViewPosition();
                    }
                    var accessor = sun.awt.AWTAccessor.getScrollPaneAdjustableAccessor();
                    accessor.setTypedValue((ScrollPaneAdjustable) getTarget().getHAdjustable(), at.x, java.awt.event.AdjustmentEvent.TRACK);
                    accessor.setTypedValue((ScrollPaneAdjustable) getTarget().getVAdjustable(), at.y, java.awt.event.AdjustmentEvent.TRACK);
                }
"""),
        # Known before the bars are: java.awt.ScrollPane asks for their room next.
        ("    public void childResized(int w, int h) {\n        synchronized (getDelegateLock()) {\n",
         "    public void childResized(int w, int h) {\n        synchronized (getDelegateLock()) {\n"
         "            getDelegate().getViewport().getView().setPreferredSize(new Dimension(w, h));\n"),
        ("    @Override\n    public void setScrollPosition(int x, int y) {", """    @Override
    public Insets getInsets() {
        JScrollPane pane = getDelegate();
        if (pane == null) return super.getInsets();
        synchronized (getDelegateLock()) {
            JScrollBar v = pane.getVerticalScrollBar(), h = pane.getHorizontalScrollBar();
            return new Insets(0, 0, h.isVisible() ? h.getHeight() : 0, v.isVisible() ? v.getWidth() : 0);
        }
    }

    private JScrollBar barOf(Adjustable adj) {
        return adj.getOrientation() == Adjustable.VERTICAL ? getDelegate().getVerticalScrollBar() : getDelegate().getHorizontalScrollBar();
    }

    @Override
    public void setScrollPosition(int x, int y) {"""),
        ("    public void setUnitIncrement(Adjustable adj, int u) {\n", "    public void setUnitIncrement(Adjustable adj, int u) {\n        synchronized (getDelegateLock()) {\n            barOf(adj).setUnitIncrement(u);\n        }\n"),
        ("    public void setValue(Adjustable adj, int v) {\n", "    public void setValue(Adjustable adj, int v) {\n        synchronized (getDelegateLock()) {\n            barOf(adj).setValue(v);\n        }\n"),
    ],
    "PlatformWindow.java": [
        ("    public void setMenuBar(MenuBar mb);\n", """    public void setMenuBar(MenuBar mb);

    /** Where the menu bar is, in the window's coordinates, or null. */
    java.awt.Rectangle getMenuBounds();

    /** The window under it is drawn anew. */
    void repaintMenu();

    /** F10 was pressed, and nobody wanted it. */
    void menuKey();
"""),
    ],
    "LWComponentPeer.java": [
        ("        sendEventToDelegate(e);\n    }\n", """        sendEventToDelegate(e);
        if (e.getID() == KeyEvent.KEY_PRESSED && ((KeyEvent) e).getKeyCode() == KeyEvent.VK_F10
                && !((InputEvent) e).isConsumed() && (((InputEvent) e).getModifiersEx()
                & (InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK | InputEvent.CTRL_DOWN_MASK)) == 0) {
            getPlatformWindow().menuKey();
        }
    }
"""),
        ("import sun.awt.CGraphicsDevice;\n", ""),
        ("import sun.java2d.metal.MTLRenderQueue;\n", ""),
        ("import sun.java2d.opengl.OGLRenderQueue;\n", ""),
        ("""        RenderQueue rq =  CGraphicsDevice.usingMetalPipeline() ?
                MTLRenderQueue.getInstance() : OGLRenderQueue.getInstance();
        rq.lock();
        try {
            rq.flushNow();
        } finally {
            rq.unlock();
        }
""", ""),
    ],
}


FONTS = ["DejaVuSans", "DejaVuSans-Bold", "DejaVuSansMono", "DejaVuSansMono-Bold", "DejaVuSerif", "DejaVuSerif-Bold"]


def read(path):
    with open(path, "rb") as f:
        return f.read()


def put(path, data):
    """Writes only what changed, so that make rebuilds only that."""
    if os.path.exists(path) and read(path) == data:
        return
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(data)


def main():
    desktop = os.path.join(sys.argv[1], "src/java.desktop")
    wanted = set()
    for root, _, names in os.walk(os.path.join(HERE, "java.desktop")):
        for name in names:
            source = os.path.join(root, name)
            target = os.path.join(desktop, os.path.relpath(source, os.path.join(HERE, "java.desktop")))
            put(target, read(source))
            wanted.add(target)
    sun = os.path.join(desktop, "macosx/classes/sun")
    paths = ["awt/FullScreenCapable.java"]
    paths += ["lwawt/" + n for n in sorted(os.listdir(os.path.join(sun, "lwawt"))) if n.endswith(".java")]
    for path in paths:
        name = os.path.basename(path)
        text = read(os.path.join(sun, path)).decode()
        for old, new in REPLACE.get(name, []):
            if old not in text:
                sys.exit("install.py: %s no longer has %r" % (name, old))
            text = text.replace(old, new)
        target = os.path.join(desktop, "orivon/classes/sun", path)
        put(target, text.encode())
        wanted.add(target)
    # SunFontManager asks for classes that only X11's fonts are of. Those of macOS are a font that is never there.
    for name in ("NativeFont.java", "NativeStrike.java"):
        target = os.path.join(desktop, "orivon/classes/sun/font", name)
        put(target, read(os.path.join(sun, "font", name)).replace(b"on OS X", b"here"))
        wanted.add(target)
    for font in FONTS:
        target = os.path.join(desktop, "orivon/data/fonts", font + ".ttf")
        put(target, read(os.path.join(sys.argv[2], font + ".ttf")))
        wanted.add(target)
    # javadoc's pages use the same fonts. jlink wants one text under one name.
    target = os.path.join(desktop, "orivon/legal/dejavufonts.md")
    put(target, read(os.path.join(sys.argv[1], "src/jdk.javadoc/share/legal/dejavufonts.md")))
    wanted.add(target)
    # GendataFontConfig.gmk looks here, and compiles it.
    put(os.path.join(desktop, "linux/data/fontconfig/fontconfig.properties"),
        read(os.path.join(HERE, "fonts/fontconfig.properties")))
    # Files that are no longer among them.
    for root, _, names in os.walk(os.path.join(desktop, "orivon")):
        for name in names:
            if os.path.join(root, name) not in wanted:
                os.remove(os.path.join(root, name))


if __name__ == "__main__":
    main()
