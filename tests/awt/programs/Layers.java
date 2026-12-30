import java.awt.*;

/** Components that lie over their window: what it draws goes under them, whoever draws last. */
public class Layers extends Hands {
    private static void colours(String what, Component c, double... places) {
        StringBuilder s = new StringBuilder(what + ":");
        for (int i = 0; i < places.length; i += 2) s.append(' ').append(String.format("%06x", colour(at(c, places[i], places[i + 1])).getRGB() & 0xffffff));
        say(s.toString());
    }

    public static void main(String[] args) throws Exception {
        Frame f = new Frame("Layers") {
            @Override
            public void paint(Graphics g) {
                g.setColor(Color.GREEN);
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(Color.RED);
                for (int y = 0; y < getHeight(); y += 4) g.drawLine(0, y, getWidth(), y + 1);
                g.fillOval(0, 0, getWidth(), getHeight());
            }
        };
        f.setLayout(null);
        Panel panel = new Panel(null);
        panel.setBackground(Color.BLUE);
        panel.setBounds(100, 100, 200, 100);
        Canvas inner = new Canvas();
        inner.setBackground(Color.YELLOW);
        inner.setBounds(50, 25, 100, 50);
        panel.add(inner);
        f.add(panel);
        f.setBounds(60, 60, 400, 300);
        f.setVisible(true);
        for (int i = 0; i < 3; i++) settle();
        colours("first", panel, .1, .1, .9, .9, .5, .5);
        for (int i = 0; i < 3; i++) {
            EventQueue.invokeAndWait(() -> f.repaint());
            settle();
            colours("the window drawn again", panel, .1, .1, .9, .9, .5, .5);
            EventQueue.invokeAndWait(() -> panel.repaint());
            settle();
            colours("the panel drawn again", panel, .1, .1, .9, .9, .5, .5);
        }
        EventQueue.invokeAndWait(() -> {
            Graphics g = f.getGraphics();
            g.setColor(Color.BLACK);
            g.fillRect(0, 0, 400, 300);
            g.drawImage(new java.awt.image.BufferedImage(400, 300, java.awt.image.BufferedImage.TYPE_INT_RGB), 0, 0, null);
            g.dispose();
        });
        settle();
        colours("drawn over at once", panel, .1, .1, .9, .9, .5, .5, -.1, .5);
        EventQueue.invokeAndWait(() -> inner.setVisible(false));
        settle();
        colours("without the canvas", panel, .1, .1, .5, .5);
        EventQueue.invokeAndWait(() -> panel.setVisible(false));
        settle();
        colours("without the panel", panel.getParent(), .5, .5);
        System.exit(0);
    }
}
