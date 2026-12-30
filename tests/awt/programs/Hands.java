import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.peer.MenuComponentPeer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * The hands of a test of AWT. On desktop Java they are java.awt.Robot. With the property `hands` they are whoever started the
 * program: each line "DO <what>" is to be done to its windows, and answered by a line on standard input (hands.mjs).
 */
class Hands {
    private static final boolean ASK = Boolean.getBoolean("hands");
    private static final BufferedReader ANSWERS = new BufferedReader(new InputStreamReader(System.in));
    private static Robot robot;

    static void say(String line) {
        System.out.println(line);
    }

    private static Robot robot() {
        try {
            if (robot == null) {
                robot = new Robot();
                robot.setAutoDelay(20);
            }
            return robot;
        } catch (AWTException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String ask(String what) {
        System.out.println("DO " + what);
        try {
            String answer = ANSWERS.readLine();
            if (answer == null) throw new IllegalStateException("nobody does what is asked");
            return answer;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Until the program has dealt with it. */
    static void settle() {
        try {
            Thread.sleep(500);
            EventQueue.invokeAndWait(() -> { });
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static void move(Point p) {
        if (ASK) ask("move " + p.x + " " + p.y);
        else robot().mouseMove(p.x, p.y);
        settle();
    }

    /** What a person sees there. */
    static Color colour(Point p) {
        return ASK ? new Color(Integer.parseInt(ask("colour " + p.x + " " + p.y), 16)) : robot().getPixelColor(p.x, p.y);
    }

    static void press(int button) {
        if (ASK) ask("press " + button);
        else robot().mousePress(InputEvent.getMaskForButton(button));
        settle();
    }

    static void release(int button) {
        if (ASK) ask("release " + button);
        else robot().mouseRelease(InputEvent.getMaskForButton(button));
        settle();
    }

    static void click(Point p, int button) {
        move(p);
        press(button);
        release(button);
    }

    static void doubleClick(Point p) {
        move(p);
        if (ASK) ask("double");
        else for (int i = 0; i < 2; i++) {
            robot().mousePress(InputEvent.BUTTON1_DOWN_MASK);
            robot().mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        }
        settle();
    }

    static void wheel(int notches) {
        if (ASK) ask("wheel " + notches);
        else robot().mouseWheel(notches);
        settle();
    }

    /** Presses a key with others held: KeyEvent.VK_ numbers, the held ones first. */
    static void key(int... codes) {
        if (ASK) {
            StringBuilder names = new StringBuilder("key");
            for (int code : codes) names.append(' ').append(name(code));
            ask(names.toString());
        } else {
            for (int code : codes) robot().keyPress(code);
            for (int i = codes.length; i-- > 0;) robot().keyRelease(codes[i]);
        }
        settle();
    }

    /** As a page names it, KeyboardEvent.key. */
    private static String name(int code) {
        return switch (code) {
            case KeyEvent.VK_CONTROL -> "Control";
            case KeyEvent.VK_SHIFT -> "Shift";
            case KeyEvent.VK_ALT -> "Alt";
            case KeyEvent.VK_UP -> "ArrowUp";
            case KeyEvent.VK_DOWN -> "ArrowDown";
            case KeyEvent.VK_LEFT -> "ArrowLeft";
            case KeyEvent.VK_RIGHT -> "ArrowRight";
            case KeyEvent.VK_ENTER -> "Enter";
            case KeyEvent.VK_ESCAPE -> "Escape";
            case KeyEvent.VK_SPACE -> "Space";
            case KeyEvent.VK_HOME -> "Home";
            case KeyEvent.VK_END -> "End";
            case KeyEvent.VK_TAB -> "Tab";
            case KeyEvent.VK_F10 -> "F10";
            default -> String.valueOf((char) Character.toLowerCase(code));
        };
    }

    /** A place on the screen, by parts of the component's size. */
    static Point at(Component c, double x, double y) {
        Point p = c.getLocationOnScreen();
        return new Point(p.x + (int) (c.getWidth() * x), p.y + (int) (c.getHeight() * y));
    }

    /** The middle of an item of a menu that is open, or of a menu in a bar: only the toolkit knows. Null if it is not shown. */
    static Point at(MenuItem item) {
        try {
            MenuComponentPeer peer = sun.awt.AWTAccessor.getMenuComponentAccessor().getPeer(item);
            if (peer.getClass().getName().startsWith("sun.awt.X11.")) {
                Object container = call(peer, "getContainer");
                if (container == null || !(boolean) call(container, "isShowing")) return null;
                call(container, "getMappingData");
                Rectangle r = (Rectangle) call(peer, "getBounds");
                Point p = (Point) method(container.getClass(), "toGlobal", Point.class).invoke(container, new Point(0, 0));
                return new Point(p.x + r.x + r.width / 2, p.y + r.y + r.height / 2);
            }
            Class<?> menus = Class.forName("sun.awt.wasm.WasmMenu");
            for (Object m = field(menus, "grabbing").get(null); m != null; m = field(menus, "child").get(m)) {
                Point p = in(m, item);
                if (p != null) return p;
            }
            for (Window w : Window.getWindows()) {
                Object window = call(sun.awt.AWTAccessor.getComponentAccessor().getPeer(w), "getPlatformWindow");
                Object bar = field(window.getClass(), "menuBar").get(window);
                Point p = bar == null ? null : in(bar, item);
                if (p != null) return p;
            }
            return null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Point in(Object menu, MenuItem item) throws ReflectiveOperationException {
        int i = ((List<?>) field(menu.getClass(), "items").get(menu)).indexOf(item);
        if (i < 0) return null;
        Rectangle r = ((Container) field(menu.getClass(), "view").get(menu)).getComponent(i).getBounds();
        Point p = (Point) call(menu, "screenLocation");
        return new Point(p.x + r.x + r.width / 2, p.y + r.y + r.height / 2);
    }

    private static Field field(Class<?> of, String name) throws ReflectiveOperationException {
        Field f = of.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Method method(Class<?> of, String name, Class<?>... parameters) throws ReflectiveOperationException {
        for (Class<?> c = of; c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name) || !java.util.Arrays.equals(m.getParameterTypes(), parameters) || m.isBridge()) continue;
                m.setAccessible(true);
                return m;
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static Object call(Object on, String name) throws ReflectiveOperationException {
        return method(on.getClass(), name).invoke(on);
    }
}
