import java.awt.*;
import java.awt.event.*;

/** Menu bars, menus, popups and checked items, by mouse, by keyboard and as they change: what the program is told, in order. */
public class Menus extends Hands {
    static Frame frame;
    static TextField field;
    static Canvas canvas;
    static Menu file, edit, more, help;
    static MenuItem open, off, one, two, cut, copy, about;
    static CheckboxMenuItem checked;
    static PopupMenu popup;

    static <T extends MenuItem> T told(T item) {
        item.addActionListener((e) -> say("action " + e.getActionCommand() + " modifiers=" + e.getModifiers() + " source=" + ((MenuItem) e.getSource()).getLabel()));
        return item;
    }

    static void make() {
        frame = new Frame("Menus");
        frame.setBounds(60, 60, 420, 300);
        file = new Menu("File");
        edit = told(new Menu("Edit"));
        more = new Menu("More");
        help = new Menu("Help");
        file.add(open = told(new MenuItem("Open...", new MenuShortcut(KeyEvent.VK_O))));
        file.add(off = told(new MenuItem("Disabled", new MenuShortcut(KeyEvent.VK_D))));
        off.setEnabled(false);
        file.addSeparator();
        file.add(checked = new CheckboxMenuItem("Checked", true));
        checked.addItemListener((e) -> say("item " + e.getItem() + " change=" + e.getStateChange() + " state=" + checked.getState()));
        file.add(more);
        more.add(one = told(new MenuItem("One")));
        more.add(two = told(new MenuItem("Two", new MenuShortcut(KeyEvent.VK_T, true))));
        two.setActionCommand("second");
        edit.add(cut = new MenuItem("Cut"));
        edit.add(copy = new MenuItem("Copy"));
        help.add(about = told(new MenuItem("About")));
        MenuBar bar = new MenuBar();
        bar.add(file);
        bar.add(help);
        bar.add(edit);
        bar.setHelpMenu(help);
        frame.setMenuBar(bar);

        popup = told(new PopupMenu("Popup"));
        popup.add("First");
        popup.add(told(new MenuItem("Second", new MenuShortcut(KeyEvent.VK_P))));
        canvas = new Canvas() {
            @Override
            public void paint(Graphics g) {
                g.setColor(Color.PINK);
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        canvas.add(popup);
        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                say("pressed " + e.getButton() + (e.isPopupTrigger() ? " popup" : ""));
                if (e.isPopupTrigger()) popup.show(canvas, e.getX(), e.getY());
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                say("released " + e.getButton());
            }
        });
        field = new TextField("text");
        field.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                say("key " + KeyEvent.getKeyText(e.getKeyCode()));
            }
        });
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                say("the field lost the focus");
            }
        });
        frame.addWindowFocusListener(new WindowAdapter() {
            @Override
            public void windowLostFocus(WindowEvent e) {
                say("the window lost the focus");
            }
        });
        frame.add(field, BorderLayout.NORTH);
        frame.add(canvas, BorderLayout.CENTER);
        frame.setVisible(true);
        field.requestFocus();
    }

    static void step(String name) {
        say("-- " + name);
    }

    static void open(MenuItem... path) {
        click(at(path[0]), 1);
        for (int i = 1; i < path.length; i++) click(at(path[i]), 1);
    }

    static String shown(MenuItem... items) {
        StringBuilder s = new StringBuilder();
        for (MenuItem i : items) s.append(' ').append(i.getLabel()).append(at(i) == null ? " hidden" : " shown");
        return s.toString();
    }

    public static void main(String[] args) throws Exception {
        // Neither the menus' windows nor their events are the program's.
        Toolkit.getDefaultToolkit().addAWTEventListener((e) -> {
            Object of = e.getSource();
            if (of instanceof Component && !(of instanceof Frame) && of != field && of != canvas
                // The insides of a text field are heard on every system.
                && !of.getClass().getName().matches("sun\\.(awt\\.X11|lwawt)\\..*")) say("foreign " + e);
        }, -1L);
        EventQueue.invokeAndWait(Menus::make);
        settle();
        settle();
        int bare = new Frame() {{ addNotify(); }}.getInsets().top;
        say("room for the bar: " + (frame.getInsets().top > bare) + ", field below it: " + (field.getY() == frame.getInsets().top));
        say("order: " + (at(file).x < at(edit).x && at(edit).x < at(help).x));

        step("an item by the mouse");
        open(file, open);
        say("closed:" + shown(open));
        step("a disabled item does nothing and stays open");
        open(file);
        click(at(off), 1);
        say("after it:" + shown(open));
        click(at(canvas, .9, .9), 1);
        say("a click elsewhere closes it:" + shown(open));
        step("a checked item");
        open(file, checked);
        open(file, checked);
        step("a submenu");
        open(file, more);
        say("open:" + shown(open, one, two));
        click(at(two), 1);
        step("pressed, dragged and released");
        move(at(file));
        press(1);
        move(at(edit));
        say("now:" + shown(open, cut));
        move(at(copy));
        release(1);
        step("the same menu twice closes it");
        open(file);
        click(at(file), 1);
        say("now:" + shown(open));
        step("the menu's own listener hears its items");
        open(edit, cut);
        step("the help menu");
        open(help, about);

        step("shortcuts");
        key(KeyEvent.VK_CONTROL, KeyEvent.VK_O);
        key(KeyEvent.VK_CONTROL, KeyEvent.VK_D);
        key(KeyEvent.VK_CONTROL, KeyEvent.VK_T);
        key(KeyEvent.VK_CONTROL, KeyEvent.VK_SHIFT, KeyEvent.VK_T);
        key(KeyEvent.VK_CONTROL, KeyEvent.VK_P);

        step("the keyboard: F10, right, down, enter");
        key(KeyEvent.VK_F10);
        say("now:" + shown(open, cut));
        key(KeyEvent.VK_RIGHT);
        say("now:" + shown(open, cut));
        key(KeyEvent.VK_DOWN);
        key(KeyEvent.VK_ENTER);
        step("into a submenu and back");
        open(file);
        for (int i = 0; i < 3; i++) key(KeyEvent.VK_DOWN);
        key(KeyEvent.VK_RIGHT);
        say("now:" + shown(open, one));
        key(KeyEvent.VK_LEFT);
        say("now:" + shown(open, one));
        key(KeyEvent.VK_ENTER);
        key(KeyEvent.VK_DOWN);
        key(KeyEvent.VK_ENTER);
        step("escape");
        open(file);
        key(KeyEvent.VK_ESCAPE);
        say("now:" + shown(open));
        key(KeyEvent.VK_A);

        step("a popup");
        click(at(canvas, .5, .5), 3);
        say("now:" + shown(popup.getItem(0), popup.getItem(1)));
        click(at(popup.getItem(1)), 1);
        say("now:" + shown(popup.getItem(0)));
        click(at(canvas, .5, .5), 3);
        key(KeyEvent.VK_DOWN);
        key(KeyEvent.VK_SPACE);
        click(at(canvas, .5, .5), 3);
        key(KeyEvent.VK_ESCAPE);
        say("now:" + shown(popup.getItem(0)));

        step("changed while it is open");
        open(file);
        MenuItem late = told(new MenuItem("Late"));
        EventQueue.invokeAndWait(() -> {
            file.insert(late, 0);
            open.setLabel("Open another");
            off.setEnabled(true);
            checked.setState(false);
        });
        settle();
        say("now:" + shown(late, open));
        click(at(off), 1);
        open(file, late);
        open(file, checked);
        EventQueue.invokeAndWait(() -> file.remove(late));
        open(file);
        say("now:" + shown(open));
        key(KeyEvent.VK_ESCAPE);

        step("menus added and removed");
        Menu extra = new Menu("Extra");
        extra.add(told(new MenuItem("Deep")));
        EventQueue.invokeAndWait(() -> frame.getMenuBar().add(extra));
        settle();
        open(extra, extra.getItem(0));
        EventQueue.invokeAndWait(() -> frame.getMenuBar().remove(edit));
        settle();
        open(extra, extra.getItem(0));
        EventQueue.invokeAndWait(() -> edit.setEnabled(false));
        EventQueue.invokeAndWait(() -> file.setEnabled(false));
        click(at(file), 1);
        say("disabled:" + shown(open));
        click(at(canvas, .9, .9), 1);
        int with = frame.getInsets().top;
        EventQueue.invokeAndWait(() -> frame.setMenuBar(null));
        settle();
        frame.validate();
        say("without a bar: " + (frame.getInsets().top < with) + ", field at the top: " + (field.getY() == frame.getInsets().top));
        key(KeyEvent.VK_CONTROL, KeyEvent.VK_O);
        System.exit(0);
    }
}
