import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.dnd.*;
import java.awt.event.KeyEvent;

import javax.swing.*;

/** Dragging within the program: AWT's drag sources and drop targets, and Swing's fields and lists, in one window and between two. */
public class Drags extends Hands {
    static Canvas from, into;
    static JTextField source, target;
    static JList<String> list;
    static JFrame other;
    static boolean refuse;

    static String action(int action) {
        return action == DnDConstants.ACTION_NONE ? "none" : action == DnDConstants.ACTION_COPY ? "copy" : action == DnDConstants.ACTION_MOVE ? "move"
            : action == DnDConstants.ACTION_LINK ? "link" : "" + action;
    }

    static Canvas canvas(Color color) {
        Canvas c = new Canvas();
        c.setBackground(color);
        c.setPreferredSize(new Dimension(150, 100));
        return c;
    }

    static void make() {
        Frame f = new Frame("Drags");
        f.setLayout(null);
        from = canvas(Color.ORANGE);
        into = canvas(Color.CYAN);
        from.setBounds(20, 50, 120, 100);
        into.setBounds(180, 50, 120, 100);
        f.add(from);
        f.add(into);
        f.setBounds(20, 20, 320, 180);
        f.setVisible(true);
        DragSourceAdapter told = new DragSourceAdapter() {
            boolean over;

            @Override
            public void dragEnter(DragSourceDragEvent e) {
                say("source: enter, " + action(e.getDropAction()));
            }

            @Override
            public void dragExit(DragSourceEvent e) {
                say("source: exit");
            }

            @Override
            public void dragDropEnd(DragSourceDropEvent e) {
                say("source: end, " + e.getDropSuccess() + " " + action(e.getDropAction()));
            }
        };
        DragSource.getDefaultDragSource().createDefaultDragGestureRecognizer(from, DnDConstants.ACTION_COPY_OR_MOVE, (e) -> {
            say("recognised: " + action(e.getDragAction()));
            e.startDrag(null, new StringSelection("cargo"), told);
        });
        new DropTarget(into, DnDConstants.ACTION_COPY_OR_MOVE, new DropTargetAdapter() {
            @Override
            public void dragEnter(DropTargetDragEvent e) {
                say("target: enter, " + action(e.getDropAction()) + " " + e.isDataFlavorSupported(DataFlavor.stringFlavor));
                if (refuse) e.rejectDrag();
            }

            @Override
            public void dropActionChanged(DropTargetDragEvent e) {
                say("target: changed, " + action(e.getDropAction()));
            }

            @Override
            public void dragExit(DropTargetEvent e) {
                say("target: exit");
            }

            @Override
            public void drop(DropTargetDropEvent e) {
                try {
                    e.acceptDrop(e.getDropAction());
                    say("target: drop, " + e.isLocalTransfer() + " " + e.getTransferable().getTransferData(DataFlavor.stringFlavor));
                    e.dropComplete(true);
                } catch (Exception x) {
                    say("target: " + x);
                    e.dropComplete(false);
                }
            }
        });

        JFrame s = new JFrame("Swing");
        source = new JTextField("some text", 12);
        source.setDragEnabled(true);
        target = new JTextField("", 12);
        s.getContentPane().setLayout(new FlowLayout());
        s.add(source);
        s.add(target);
        s.setBounds(20, 230, 320, 120);
        s.setVisible(true);
        other = new JFrame("Other");
        DefaultListModel<String> model = new DefaultListModel<>();
        model.addAll(java.util.List.of("one", "two", "three"));
        list = new JList<>(model);
        list.setDragEnabled(true);
        list.setDropMode(DropMode.INSERT);
        list.setTransferHandler(new TransferHandler() {
            @Override
            public int getSourceActions(JComponent c) {
                return MOVE;
            }

            @Override
            protected Transferable createTransferable(JComponent c) {
                return new StringSelection(list.getSelectedValue());
            }

            @Override
            public boolean canImport(TransferSupport t) {
                return t.isDrop() && t.isDataFlavorSupported(DataFlavor.stringFlavor);
            }

            @Override
            public boolean importData(TransferSupport t) {
                try {
                    String value = (String) t.getTransferable().getTransferData(DataFlavor.stringFlavor);
                    int at = ((JList.DropLocation) t.getDropLocation()).getIndex(), old = model.indexOf(value);
                    model.add(at, value);
                    if (old >= 0) model.remove(old < at ? old : old + 1);
                    return true;
                } catch (Exception e) {
                    say("list: " + e);
                    return false;
                }
            }
        });
        other.add(list);
        other.setBounds(400, 230, 200, 200);
        other.setVisible(true);
    }

    static void drag(Point a, Point b, boolean drop) {
        move(a);
        press(1);
        for (int i = 1; i <= 4; i++) move(new Point(a.x + (b.x - a.x) * i / 4, a.y + (b.y - a.y) * i / 4));
        if (drop) release(1);
        settle();
    }

    /** Of the field's text, among its first four. */
    static Point letter() {
        Point p = source.getLocationOnScreen();
        return new Point(p.x + source.getInsets().left + source.getFontMetrics(source.getFont()).charWidth('m') * 2, p.y + source.getHeight() / 2);
    }

    public static void main(String[] args) throws Exception {
        EventQueue.invokeAndWait(Drags::make);
        for (int i = 0; i < 3; i++) settle();
        Point a = at(from, .5, .5), b = at(into, .5, .5);
        say("-- moved");
        drag(a, b, true);
        say("-- over it and away, dropped on nothing");
        drag(a, b, false);
        move(at(from, .5, .5));
        release(1);
        settle();
        say("-- refused");
        refuse = true;
        drag(a, b, true);
        refuse = false;
        say("-- escape");
        drag(a, b, false);
        key(KeyEvent.VK_ESCAPE);
        settle();
        release(1);
        settle();
        say("-- a drag after it");
        drag(a, b, true);

        say("-- text from field to field");
        EventQueue.invokeAndWait(() -> {
            source.requestFocus();
            source.select(0, 4);
        });
        settle();
        drag(letter(), at(target, .5, .5), true);
        say("fields: [" + source.getText() + "] [" + target.getText() + "]");
        say("-- a row of a list");
        Rectangle[] rows = new Rectangle[2];
        EventQueue.invokeAndWait(() -> {
            rows[0] = list.getCellBounds(0, 0);
            rows[1] = list.getCellBounds(2, 2);
        });
        Point p = list.getLocationOnScreen();
        click(new Point(p.x + 10, p.y + rows[0].height / 2), 1);
        settle();
        drag(new Point(p.x + 10, p.y + rows[0].height / 2), new Point(p.x + 10, p.y + rows[1].y + rows[1].height - 2), true);
        say("list: " + list.getModel());
        say("-- from one window into another");
        EventQueue.invokeAndWait(() -> {
            source.requestFocus();
            source.setText("again");
            source.selectAll();
        });
        settle();
        drag(letter(), new Point(list.getLocationOnScreen().x + 10, list.getLocationOnScreen().y + 3), true);
        say("list: " + list.getModel() + " field: [" + source.getText() + "]");
        System.exit(0);
    }
}
