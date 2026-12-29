/*
 * browser-jvm: AWT for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */
package sun.awt.wasm;

import java.awt.Component;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DragGestureEvent;
import java.awt.dnd.DragGestureListener;
import java.awt.dnd.DragSource;
import java.awt.dnd.InvalidDnDOperationException;
import java.awt.dnd.MouseDragGestureRecognizer;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;

import sun.awt.dnd.SunDragSourceContextPeer;
import sun.awt.dnd.SunDropTargetContextPeer;
import sun.awt.dnd.SunDropTargetEvent;

/**
 * A drag from one of the program's components to another, in the same window or in another. While it lasts it has the mouse
 * and the keyboard, as X11's has. The page's own drags are not seen here.
 */
final class WasmDrag extends SunDragSourceContextPeer implements Runnable {
    /** What the pointer or the keys did: id 0 for the end of it all. */
    private record Step(int id, Point at, int modifiers) {
    }

    private static volatile WasmDrag current;

    private final LinkedBlockingQueue<Step> steps = new LinkedBlockingQueue<>();
    private final Targets targets = new Targets();
    private long[] formats;
    private int sourceActions;

    // The drag thread's.
    private Component over;       // the window under the pointer
    private Point at = WasmToolkit.mouseLocation();
    private int accepted = DnDConstants.ACTION_NONE;

    WasmDrag(DragGestureEvent trigger) {
        super(trigger);
    }

    @Override
    protected void startDrag(Transferable transferable, long[] formats, Map<Long, DataFlavor> formatMap) {
        this.formats = formats;
        sourceActions = getDragSourceContext().getSourceActions();
        SunDropTargetContextPeer.setCurrentJVMLocalSourceTransferable(transferable);
        setNativeContext(1);
        WasmToolkit.showCursor(getCursor());
        current = this;
        // Its own thread: it waits for what drop targets answer, and the toolkit's must go on showing the windows.
        Thread thread = new Thread(null, this, "Drag", 0, false);
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    protected void setNativeCursor(long context, Cursor cursor, int type) {
        if (current == this) WasmToolkit.showCursor(cursor);
    }

    // ---- what the page says, on the toolkit thread: true if a drag has taken it ----

    static boolean mouse(int id, Point at, int modifiers) {
        WasmDrag drag = current;
        if (drag == null) return false;
        if (id == MouseEvent.MOUSE_DRAGGED || id == MouseEvent.MOUSE_MOVED || id == MouseEvent.MOUSE_RELEASED) drag.steps.add(new Step(id, at, modifiers));
        return true;
    }

    static boolean key(int id, int code, int modifiers) {
        WasmDrag drag = current;
        if (drag == null) return false;
        if (id == KeyEvent.KEY_PRESSED && code == KeyEvent.VK_ESCAPE) drag.steps.add(new Step(0, null, modifiers));
        else if (code == KeyEvent.VK_CONTROL || code == KeyEvent.VK_SHIFT) drag.steps.add(new Step(MouseEvent.MOUSE_DRAGGED, null, modifiers));
        return true;
    }

    // ---- the drag ----

    @Override
    public void run() {
        try {
            for (;;) {
                Step step = steps.take();
                // Only the newest place counts.
                while (step.id == MouseEvent.MOUSE_DRAGGED && steps.peek() != null && steps.peek().id == MouseEvent.MOUSE_DRAGGED) step = steps.take();
                if (step.at != null) at = step.at;
                if (step.id == 0) {
                    abandon(step.modifiers);
                    return;
                }
                if (step.id != MouseEvent.MOUSE_RELEASED) {
                    move(step.modifiers);
                    continue;
                }
                if (over != null && accepted != DnDConstants.ACTION_NONE) {
                    Point p = inWindow();
                    // Answered by Targets.doDropDone.
                    targets.post(over, p.x, p.y, accepted, sourceActions, formats, SunDropTargetEvent.MOUSE_DROPPED, false);
                } else abandon(step.modifiers);
                return;
            }
        } catch (InterruptedException e) {
            finish(false, DnDConstants.ACTION_NONE);
        }
    }

    private Point inWindow() {
        Point p = new Point(at), origin = over.getLocationOnScreen();
        p.translate(-origin.x, -origin.y);
        return p;
    }

    private void move(int modifiers) {
        int action = convertModifiersToDropAction(modifiers, sourceActions);
        WasmWindow window = WasmWindow.at(at);
        Component now = window == null ? null : window.getPeer().getTarget();
        boolean entered = now != over;
        if (entered) leave(modifiers);
        over = now;
        if (now != null && now.isShowing()) {
            Point p = inWindow();
            answered(targets.post(now, p.x, p.y, action, sourceActions, formats,
                entered ? SunDropTargetEvent.MOUSE_ENTERED : SunDropTargetEvent.MOUSE_DRAGGED, true), modifiers);
        }
        postDragSourceDragEvent(accepted, modifiers, at.x, at.y, DISPATCH_MOUSE_MOVED);
    }

    private void answered(int action, int modifiers) {
        if (action != DnDConstants.ACTION_NONE) {
            postDragSourceDragEvent(action, modifiers, at.x, at.y, accepted == DnDConstants.ACTION_NONE ? DISPATCH_ENTER : DISPATCH_MOTION);
        } else if (accepted != DnDConstants.ACTION_NONE) dragExit(at.x, at.y);
        accepted = action;
    }

    private void leave(int modifiers) {
        tellLeft();
        answered(DnDConstants.ACTION_NONE, modifiers);
    }

    private void tellLeft() {
        if (over != null) targets.post(over, 0, 0, DnDConstants.ACTION_NONE, DnDConstants.ACTION_NONE, null, SunDropTargetEvent.MOUSE_EXITED, true);
        over = null;
    }

    /** Ends with no drop: the source hears of it first, as on X11. */
    private void abandon(int modifiers) {
        answered(DnDConstants.ACTION_NONE, modifiers);
        finish(false, DnDConstants.ACTION_NONE);
        tellLeft();
    }

    private void finish(boolean success, int action) {
        if (current != this) return;
        current = null;
        WasmToolkit.showCursor(null);
        dragDropFinished(success, action, at.x, at.y);
    }

    /** The side of the components that are dropped on. */
    private final class Targets extends SunDropTargetContextPeer {
        int post(Component window, int x, int y, int action, int actions, long[] formats, int event, boolean wait) {
            return postDropTargetEvent(window, x, y, action, actions, formats, 1, event, wait);
        }

        @Override
        protected Object getNativeData(long format) throws IOException {
            throw new IOException("only what this program drags is dropped here");
        }

        @Override
        protected void doDropDone(boolean success, int action, boolean isLocal) {
            finish(success, action);
        }
    }

    // ---- how a drag begins ----

    static final class Recognizer extends MouseDragGestureRecognizer {
        private static final long serialVersionUID = 1;
        private static final int BUTTONS = InputEvent.BUTTON1_DOWN_MASK | InputEvent.BUTTON2_DOWN_MASK | InputEvent.BUTTON3_DOWN_MASK;

        Recognizer(DragSource source, Component component, int actions, DragGestureListener listener) {
            super(source, component, actions, listener);
        }

        private int action(MouseEvent e) {
            int buttons = e.getModifiersEx() & BUTTONS;
            if (buttons != InputEvent.BUTTON1_DOWN_MASK && buttons != InputEvent.BUTTON2_DOWN_MASK) return DnDConstants.ACTION_NONE;
            return convertModifiersToDropAction(e.getModifiersEx(), getSourceActions());
        }

        @Override
        public void mousePressed(MouseEvent e) {
            events.clear();
            if (action(e) != DnDConstants.ACTION_NONE) appendEvent(e);
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            events.clear();
        }

        @Override
        public void mouseEntered(MouseEvent e) {
            events.clear();
        }

        @Override
        public void mouseExited(MouseEvent e) {
            if (action(e) == DnDConstants.ACTION_NONE) events.clear();
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (events.isEmpty()) return;
            int action = action(e);
            if (action == DnDConstants.ACTION_NONE) return;
            Point from = ((MouseEvent) events.get(0)).getPoint();
            int threshold = DragSource.getDragThreshold();
            if (Math.abs(from.x - e.getX()) <= threshold && Math.abs(from.y - e.getY()) <= threshold) appendEvent(e);
            else {
                try {
                    fireDragGestureRecognized(action, from);
                } catch (InvalidDnDOperationException again) {
                    // Another drag has not ended yet.
                    events.clear();
                }
            }
        }
    }
}
