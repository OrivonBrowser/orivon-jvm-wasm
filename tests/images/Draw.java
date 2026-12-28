// What Java2D draws into a picture: shapes, edges, gradients, clips, composites and transforms, each as a checksum of
// the pixels. A picture that differs is found by the name of its step.
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.util.zip.CRC32;

public class Draw {
    static String sum(BufferedImage image) {
        CRC32 crc = new CRC32();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int p = image.getRGB(x, y);
                crc.update(p >>> 24);
                crc.update(p >>> 16);
                crc.update(p >>> 8);
                crc.update(p);
            }
        }
        return "%08x".formatted(crc.getValue());
    }

    interface Step { void draw(Graphics2D g); }

    static void step(String name, int type, Step step) {
        BufferedImage image = new BufferedImage(240, 160, type);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 240, 160);
        step.draw(g);
        g.dispose();
        System.out.println(name + " " + sum(image));
    }

    static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    static Shape star(double cx, double cy, double r) {
        Path2D p = new Path2D.Double();
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 4 / 5 - Math.PI / 2;
            if (i == 0) p.moveTo(cx + r * Math.cos(a), cy + r * Math.sin(a));
            else p.lineTo(cx + r * Math.cos(a), cy + r * Math.sin(a));
        }
        p.closePath();
        return p;
    }

    static BufferedImage photo() {
        BufferedImage image = new BufferedImage(64, 48, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 48; y++) {
            for (int x = 0; x < 64; x++) {
                image.setRGB(x, y, Math.min(255, 60 + x * 4) << 24 | (x * 4) << 16 | (y * 5) << 8 | (x * y & 255));
            }
        }
        return image;
    }

    public static void main(String[] args) {
        int[] types = {BufferedImage.TYPE_INT_RGB, BufferedImage.TYPE_INT_ARGB, BufferedImage.TYPE_INT_ARGB_PRE,
            BufferedImage.TYPE_3BYTE_BGR, BufferedImage.TYPE_4BYTE_ABGR, BufferedImage.TYPE_USHORT_565_RGB,
            BufferedImage.TYPE_BYTE_GRAY, BufferedImage.TYPE_BYTE_INDEXED};
        for (int t : types) {
            step("lines and fills, type " + t, t, (g) -> {
                g.setColor(new Color(200, 30, 60));
                g.fillRect(10, 10, 60, 40);
                g.setColor(new Color(20, 90, 200, 128));
                g.fillOval(40, 20, 80, 80);
                g.setColor(Color.BLACK);
                for (int i = 0; i < 160; i += 7) g.drawLine(0, i, 239, 159 - i);
                g.setXORMode(Color.YELLOW);
                g.fillRoundRect(120, 60, 90, 70, 20, 30);
            });
            step("smooth shapes, type " + t, t, (g) -> {
                smooth(g);
                g.setPaint(new GradientPaint(0, 0, Color.ORANGE, 200, 120, new Color(0, 60, 120, 90)));
                g.fill(star(120, 80, 75));
                g.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10, new float[] {12, 9}, 3));
                g.setColor(new Color(10, 120, 40));
                g.draw(new CubicCurve2D.Double(5, 150, 80, -60, 160, 220, 235, 10));
            });
            step("a scaled picture, type " + t, t, (g) -> {
                BufferedImage p = photo();
                g.drawImage(p, 0, 0, null);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(p, 70, 0, 160, 70, null);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.rotate(0.3, 60, 120);
                g.drawImage(p, 10, 75, 100, 60, null);
            });
        }
        step("radial and linear gradients", BufferedImage.TYPE_INT_ARGB, (g) -> {
            smooth(g);
            float[] at = {0, 0.4f, 1};
            Color[] colours = {Color.RED, Color.GREEN, new Color(0, 0, 255, 60)};
            g.setPaint(new RadialGradientPaint(new Point(80, 80), 70, at, colours, MultipleGradientPaint.CycleMethod.REFLECT));
            g.fillRect(0, 0, 120, 160);
            g.setPaint(new LinearGradientPaint(120, 0, 170, 50, at, colours, MultipleGradientPaint.CycleMethod.REPEAT));
            g.fillRect(120, 0, 120, 160);
        });
        step("clips and texture", BufferedImage.TYPE_INT_RGB, (g) -> {
            smooth(g);
            g.clip(star(100, 80, 70));
            g.setPaint(new TexturePaint(photo(), new Rectangle(5, 5, 30, 20)));
            g.fillRect(0, 0, 240, 160);
            g.setClip(new Ellipse2D.Double(150, 20, 80, 120));
            g.shear(0.4, 0);
            g.fillRect(0, 0, 240, 160);
        });
        int[] rules = {AlphaComposite.CLEAR, AlphaComposite.SRC, AlphaComposite.DST_OVER, AlphaComposite.SRC_IN,
            AlphaComposite.DST_OUT, AlphaComposite.SRC_ATOP, AlphaComposite.XOR};
        for (int rule : rules) {
            step("composite " + rule, BufferedImage.TYPE_INT_ARGB, (g) -> {
                g.setComposite(AlphaComposite.Src);
                g.setColor(new Color(0, 0, 0, 0));
                g.fillRect(0, 0, 240, 160);
                g.setColor(new Color(40, 160, 90, 180));
                g.fillRect(20, 20, 120, 100);
                smooth(g);
                g.setComposite(AlphaComposite.getInstance(rule, 0.7f));
                g.setColor(new Color(220, 50, 160, 200));
                g.fill(new Ellipse2D.Double(80, 40, 130, 100));
            });
        }
        BufferedImage p = photo();
        float[] kernel = {0.05f, 0.1f, 0.05f, 0.1f, 0.4f, 0.1f, 0.05f, 0.1f, 0.05f};
        System.out.println("convolve " + sum(new ConvolveOp(new Kernel(3, 3, kernel), ConvolveOp.EDGE_NO_OP, null).filter(p, null)));
        byte[] inverted = new byte[256];
        for (int i = 0; i < 256; i++) inverted[i] = (byte) (255 - i);
        System.out.println("lookup " + sum(new LookupOp(new ByteLookupTable(0, inverted), null).filter(p, null)));
        System.out.println("rescale " + sum(new RescaleOp(1.3f, -20, null).filter(p, null)));
        AffineTransform turn = AffineTransform.getRotateInstance(0.5, 32, 24);
        for (int kind = 1; kind <= 3; kind++) {
            System.out.println("affine " + kind + " " + sum(new AffineTransformOp(turn, kind).filter(p, null)));
        }
        Area area = new Area(star(50, 50, 45));
        area.subtract(new Area(new Ellipse2D.Double(30, 30, 40, 40)));
        area.exclusiveOr(new Area(new Rectangle(40, 10, 20, 80)));
        System.out.println("area " + area.getBounds() + " " + area.contains(50, 12) + " " + area.isSingular());
    }
}
