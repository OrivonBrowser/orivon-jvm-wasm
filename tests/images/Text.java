// Letters: measured, laid out and drawn from a font read from a file.
import java.awt.*;
import java.awt.font.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.text.*;

public class Text {
    static String round(double v) { return "%.3f".formatted(v); }

    static void draw(String name, Font font, String text, Object hint, AffineTransform at) {
        BufferedImage image = new BufferedImage(360, 90, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 360, 90);
        g.setColor(Color.BLACK);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, hint);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        g.setFont(font);
        if (at != null) g.transform(at);
        g.drawString(text, 10, 50);
        g.dispose();
        System.out.println(name + " " + Draw.sum(image));
    }

    public static void main(String[] args) throws Exception {
        Font base = Font.createFont(Font.TRUETYPE_FONT, new File("DejaVuSans.ttf"));
        System.out.println(base.getFamily() + ", " + base.getFontName() + ", " + base.getNumGlyphs() + " glyphs");
        FontRenderContext frc = new FontRenderContext(null, true, true);
        String[] texts = {"Hello, world", "AVAWATa fi ffl", "\u00e9\u00fc\u0159 \u0416\u0444 \u03a9\u03b1",
            "\u0633\u0644\u0627\u0645 \u05e9\u05dc\u05d5\u05dd", "e\u0301 A\u030a \u2192 \u2603"};
        for (float size : new float[] {9, 12, 13.5f, 24, 40}) {
            Font font = base.deriveFont(size);
            LineMetrics m = font.getLineMetrics("Ag", frc);
            System.out.println(size + ": " + round(m.getAscent()) + " " + round(m.getDescent()) + " " + round(m.getHeight()));
            for (String text : texts) {
                GlyphVector v = font.layoutGlyphVector(frc, text.toCharArray(), 0, text.length(), Font.LAYOUT_LEFT_TO_RIGHT);
                Rectangle2D b = v.getVisualBounds();
                StringBuilder codes = new StringBuilder();
                for (int i = 0; i < v.getNumGlyphs(); i++) codes.append(' ').append(v.getGlyphCode(i));
                System.out.println("  " + round(font.getStringBounds(text, frc).getWidth()) + " " + round(b.getX()) + " " + round(b.getY())
                    + " " + round(b.getWidth()) + " " + round(b.getHeight()) + codes);
            }
        }
        Object[][] hints = {{"none", RenderingHints.VALUE_TEXT_ANTIALIAS_OFF}, {"grey", RenderingHints.VALUE_TEXT_ANTIALIAS_ON},
            {"gasp", RenderingHints.VALUE_TEXT_ANTIALIAS_GASP}, {"lcd", RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB}};
        for (Object[] h : hints) {
            for (int i = 0; i < texts.length; i++) {
                draw(h[0] + " 12 " + i, base.deriveFont(12f), texts[i], h[1], null);
                draw(h[0] + " 30 " + i, base.deriveFont(30f), texts[i], h[1], null);
            }
            draw(h[0] + " bold italic", base.deriveFont(Font.BOLD | Font.ITALIC, 20f), texts[0], h[1], null);
            draw(h[0] + " turned", base.deriveFont(22f), texts[0], h[1], AffineTransform.getRotateInstance(0.2, 10, 20));
            draw(h[0] + " twice", base.deriveFont(12f), texts[0], h[1], AffineTransform.getScaleInstance(2, 1.5));
        }
        Font font = base.deriveFont(16f);
        AttributedString mixed = new AttributedString("Some words that are broken into lines, with \u05e9\u05dc\u05d5\u05dd in them.");
        mixed.addAttribute(TextAttribute.FONT, font);
        mixed.addAttribute(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON, 5, 10);
        mixed.addAttribute(TextAttribute.FOREGROUND, Color.RED, 11, 15);
        LineBreakMeasurer lines = new LineBreakMeasurer(mixed.getIterator(), frc);
        BufferedImage image = new BufferedImage(200, 120, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        float y = 0;
        while (lines.getPosition() < 53) {
            TextLayout line = lines.nextLayout(180);
            y += line.getAscent();
            line.draw(g, 5, y);
            y += line.getDescent() + line.getLeading();
            System.out.println("line of " + line.getCharacterCount() + ", " + round(line.getAdvance()) + " wide, caret " + round(line.getCaretInfo(TextHitInfo.leading(3))[0]));
        }
        System.out.println("lines " + Draw.sum(image));
        Shape outline = font.deriveFont(60f).createGlyphVector(frc, "g&").getOutline(20, 70);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.fill(outline);
        System.out.println("outline " + Draw.sum(image));
    }
}
