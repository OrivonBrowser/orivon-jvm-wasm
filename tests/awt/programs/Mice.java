import java.awt.*;
import java.awt.event.*;

/** The five buttons of a mouse, one and two at a time, and where a program is told the pointer went when it leaves. */
public class Mice extends Hands {
    static String line(String what, MouseEvent e) {
        return what + ": button=" + e.getButton() + " at " + e.getX() + "," + e.getY() + " clicks=" + e.getClickCount()
            + " down=[" + InputEvent.getModifiersExText(e.getModifiersEx()) + "]" + (e.isPopupTrigger() ? " popup" : "");
    }

    public static void main(String[] args) throws Exception {
        Frame f = new Frame("Mice");
        Canvas c = new Canvas();
        c.setPreferredSize(new Dimension(300, 200));
        f.add(c);
        MouseAdapter all = new MouseAdapter() {
            // X11 tells of no click and no dragging with the fourth and fifth; Windows, macOS and ours do.
            @Override public void mousePressed(MouseEvent e) { say(line("pressed", e)); }
            @Override public void mouseReleased(MouseEvent e) { say(line("released", e)); }
            @Override public void mouseClicked(MouseEvent e) { if (e.getButton() <= 3) say(line("clicked", e)); }
            @Override public void mouseEntered(MouseEvent e) { say(line("entered", e)); }
            @Override public void mouseExited(MouseEvent e) { say(line("exited", e)); }
            @Override public void mouseDragged(MouseEvent e) { say(line("dragged", e)); }
        };
        c.addMouseListener(all);
        c.addMouseMotionListener(all);
        f.pack();
        f.setLocation(100, 100);
        f.setVisible(true);
        Thread.sleep(1500);
        say("five buttons: " + (MouseInfo.getNumberOfButtons() >= 5) + ", extra ones enabled: " + Toolkit.getDefaultToolkit().areExtraMouseButtonsEnabled());
        Point p = c.getLocationOnScreen();
        for (int button = 1; button <= 5; button++) {
            say("-- " + button);
            click(new Point(p.x + 50, p.y + 40), button);
        }
        say("-- left and forward");
        press(1);
        press(5);
        release(5);
        release(1);
        say("-- away");
        move(new Point(p.x + 400, p.y + 300));
        say("-- back in, and out at the left");
        move(new Point(p.x + 10, p.y + 100));
        move(new Point(p.x - 60, p.y + 90));
        System.exit(0);
    }
}
