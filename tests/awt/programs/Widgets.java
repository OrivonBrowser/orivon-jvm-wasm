import java.awt.*;
import java.awt.event.*;
import java.util.Arrays;

/** AWT's List, Choice and ScrollPane, used by mouse, wheel and keyboard: what they answer and what the program is told. */
public class Widgets extends Hands {
    static List many, single;
    static Choice choice;
    static ScrollPane pane;
    static Canvas inside;
    static TextField field;

    static void row(List list, int row, boolean twice) {
        // Rows are as high as the font asks: looked for, not known.
        FontMetrics m = list.getFontMetrics(list.getFont());
        Point p = at(list, .3, 0);
        p.y += 4 + row * rowHeight(list, m) + m.getHeight() / 2;
        if (twice) doubleClick(p);
        else click(p, 1);
    }

    private static int rowHeight(List list, FontMetrics m) {
        return (list.getMinimumSize(8).height - list.getMinimumSize(4).height) / 4;
    }

    static void tell(String what) {
        say(what + ": many=" + Arrays.toString(many.getSelectedIndexes()) + " single=" + Arrays.toString(single.getSelectedIndexes())
            + " choice=" + choice.getSelectedItem());
    }

    static void where(String what) {
        Point child = inside.getLocation();
        say(what + ": position=" + pane.getScrollPosition().x + "," + pane.getScrollPosition().y + " child=" + child.x + "," + child.y
            + " unit=" + pane.getVAdjustable().getUnitIncrement());
    }

    static void make() {
        Frame f = new Frame("Widgets");
        f.setLayout(null);
        many = new List(4, true);
        single = new List(4, false);
        choice = new Choice();
        for (int i = 0; i < 12; i++) many.add("row " + i);
        for (int i = 0; i < 3; i++) single.add("one " + i);
        for (String s : new String[] {"red", "green", "blue"}) choice.add(s);
        many.addItemListener((e) -> say("many: item " + e.getItem() + " change=" + e.getStateChange()));
        many.addActionListener((e) -> say("many: action " + e.getActionCommand()));
        single.addItemListener((e) -> say("single: item " + e.getItem() + " change=" + e.getStateChange()));
        single.addActionListener((e) -> say("single: action " + e.getActionCommand()));
        choice.addItemListener((e) -> say("choice: item " + e.getItem() + " change=" + e.getStateChange()));
        inside = new Canvas() {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(400, 400);
            }
        };
        pane = new ScrollPane();
        pane.add(inside);
        pane.getVAdjustable().addAdjustmentListener((e) -> say("pane: down to " + e.getValue()));
        pane.getHAdjustable().addAdjustmentListener((e) -> say("pane: right to " + e.getValue()));
        field = new TextField("text");
        Component[] all = {many, single, choice, pane, field};
        int[][] at = {{20, 60, 150, 100}, {200, 60, 150, 100}, {20, 180, 150, 30}, {200, 180, 160, 160}, {20, 240, 150, 30}};
        for (int i = 0; i < all.length; i++) {
            all[i].setBounds(at[i][0], at[i][1], at[i][2], at[i][3]);
            f.add(all[i]);
        }
        f.setBounds(60, 60, 400, 380);
        f.setVisible(true);
        field.requestFocus();
    }

    public static void main(String[] args) throws Exception {
        EventQueue.invokeAndWait(Widgets::make);
        settle();
        settle();
        say("extra buttons: " + Toolkit.getDefaultToolkit().areExtraMouseButtonsEnabled());

        say("-- several rows");
        row(many, 0, false);
        tell("0");
        row(many, 1, false);
        tell("1");
        row(many, 1, false);
        tell("1 again");
        row(many, 2, true);
        tell("2 twice");
        many.deselect(2);
        say("-- several rows by the keyboard");
        key(KeyEvent.VK_DOWN);
        tell("down");
        key(KeyEvent.VK_SPACE);
        tell("space");
        key(KeyEvent.VK_SPACE);
        tell("space again");
        EventQueue.invokeAndWait(() -> {
            many.select(5);
            many.select(7);
            many.deselect(5);
        });
        tell("by the program");

        say("-- one row");
        row(single, 1, false);
        tell("1");
        row(single, 1, false);
        tell("1 again");
        row(single, 2, true);
        tell("2 twice");
        key(KeyEvent.VK_UP);
        tell("up");
        key(KeyEvent.VK_ENTER);

        say("-- a choice");
        click(at(choice, .5, .5), 1);
        key(KeyEvent.VK_ESCAPE);
        tell("escape");
        key(KeyEvent.VK_DOWN);
        tell("down");
        key(KeyEvent.VK_DOWN);
        tell("down");
        key(KeyEvent.VK_DOWN);
        tell("at the end");
        key(KeyEvent.VK_UP);
        tell("up");

        say("-- a scroll pane");
        where("first");
        move(at(pane, .3, .3));
        wheel(2);
        where("two notches");
        wheel(-1);
        where("one back");
        EventQueue.invokeAndWait(() -> pane.setScrollPosition(30, 50));
        settle();
        where("setScrollPosition");
        EventQueue.invokeAndWait(() -> pane.getVAdjustable().setUnitIncrement(10));
        wheel(1);
        where("a notch of 10");
        EventQueue.invokeAndWait(() -> pane.setWheelScrollingEnabled(false));
        wheel(1);
        where("a notch that is off");
        Insets in = pane.getInsets();
        Dimension view = pane.getViewportSize();
        say("room for the bars: " + (in.right == pane.getVScrollbarWidth() || in.right > 0) + ", viewport: "
            + (view.width == pane.getWidth() - in.left - in.right && view.height == pane.getHeight() - in.top - in.bottom)
            + ", the end: " + (pane.getVAdjustable().getMaximum() - pane.getVAdjustable().getVisibleAmount() == 400 - view.height));
        System.exit(0);
    }
}
