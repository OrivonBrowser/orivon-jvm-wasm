import java.util.Locale;
import java.util.zip.CRC32;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.PathElement;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Stage;

/** JavaFX's text that needs shaping: joined letters, ligatures, marks, both directions. How wide it is, where its carets stand and each pixel of it. */
public class FxText extends Application {
    /**
     * A name, and a text. None holds a letter that DejaVu lacks, which Pango draws as a box with its number, nor a joiner (U+200C, U+200D), for which
     * desktop JavaFX draws the glyph of a missing letter over the text.
     */
    static final String[][] TEXTS = {
        {"latin", "Office AVAST Tomato 123"},
        {"arabic word", "\u0645\u0631\u062d\u0628\u0627"},
        {"arabic sentence", "\u0627\u0644\u0633\u0644\u0627\u0645 \u0639\u0644\u064a\u0643\u0645\u060c \u0643\u064a\u0641 \u062d\u0627\u0644\u0643\u061f"},
        {"lam alef", "\u0644\u0627 \u0644\u0623 \u0644\u0625 \u0644\u0622 \u0628\u0644\u0627"},
        {"arabic marks", "\u0645\u064f\u062d\u064e\u0645\u0651\u064e\u062f\u064c"},
        {"arabic numbers", "\u0633\u0646\u0629 2026 \u0648 \u0662\u0660\u0662\u0666"},
        {"arabic alone", "\u0639"},
        {"persian", "\u067e\u0646\u062c\u0627\u0647 \u06a9\u062a\u0627\u0628 \u06af\u0631\u0645"},
        {"urdu", "\u0679\u06be\u06cc\u06a9"},
        {"hebrew", "\u05e9\u05dc\u05d5\u05dd \u05e2\u05d5\u05dc\u05dd"},
        {"hebrew points", "\u05e9\u05c1\u05b8\u05dc\u05d5\u05b9\u05dd"},
        {"brackets", "\u05d0(\u05d1)[\u05d2] <\u05d3>"},
        {"mixed", "The word \u0645\u0631\u062d\u0628\u0627 means hello, \u05e9\u05dc\u05d5\u05dd too (2)."},
        {"arabic around latin", "\u0647\u0630\u0627 JavaFX \u062c\u064a\u062f"},
        {"combining", "e\u0301 a\u0308 n\u0303 o\u0302\u0301"},
        {"nko", "\u07d2\u07de\u07cf"},
        {"lao", "\u0eaa\u0eb0\u0e9a\u0eb2\u0e8d\u0e94\u0eb5"},
        {"two lines", "\u0645\u0631\u062d\u0628\u0627\n\u0628\u0643\u0645"},
    };

    static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    static String pixels(javafx.scene.Node node) {
        SnapshotParameters how = new SnapshotParameters();
        how.setFill(Color.WHITE);
        WritableImage image = node.snapshot(how, null);
        int w = (int) image.getWidth(), h = (int) image.getHeight();
        int[] argb = new int[w * h];
        image.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), argb, 0, w);
        CRC32 sum = new CRC32();
        int dark = 0;
        for (int p : argb) {
            for (int s = 0; s < 32; s += 8) sum.update(p >> s);
            if ((p & 255) < 128) dark++;
        }
        return w + "x" + h + " dark=" + dark + " sum=" + Long.toHexString(sum.getValue());
    }

    /** Where the caret stands before each character: the first place of its shape. */
    static String carets(Text text) {
        StringBuilder all = new StringBuilder();
        for (int i = 0; i <= text.getText().length(); i++) {
            for (PathElement e : text.caretShape(i, true)) {
                if (e instanceof MoveTo m) all.append(' ').append(number(m.getX()));
                else if (e instanceof LineTo l && l.getY() < 0) all.append('?');
            }
        }
        return all.toString();
    }

    static double width(String string) {
        Text text = new Text(string);
        text.setFont(Font.font("DejaVu Sans", 16));
        return text.getLayoutBounds().getWidth();
    }

    static void look(String what, Font font, String string) {
        Text text = new Text(string);
        text.setFont(font);
        Bounds b = text.getLayoutBounds();
        System.out.println(what + ": " + number(b.getWidth()) + "x" + number(b.getHeight()) + " " + pixels(text));
        System.out.println("  carets" + carets(text));
    }

    @Override
    public void start(Stage stage) {
        stage.setScene(new Scene(new Pane(), 100, 100));
        try {
            for (String[] one : TEXTS) look(one[0], Font.font("DejaVu Sans", 16), one[1]);
            for (int i : new int[] {2, 3, 4, 9, 12}) {
                look(TEXTS[i][0] + ", bold 23.5", Font.font("DejaVu Sans", FontWeight.BOLD, 23.5), TEXTS[i][1]);
                look(TEXTS[i][0] + ", mono 13", Font.font("DejaVu Sans Mono", 13), TEXTS[i][1]);
                look(TEXTS[i][0] + ", serif 40", Font.font("DejaVu Serif", 40), TEXTS[i][1]);
            }
            // Not wrapped: desktop Java's own PrismTextLayout throws ArrayIndexOutOfBoundsException for Arabic on more lines.
            // The words themselves desktop JavaFX puts in the wrong order, the first one left: held is that each is shaped by its own script.
            String hebrew = TEXTS[9][1], arabic = TEXTS[1][1];
            for (String both : new String[] {hebrew + " " + arabic, arabic + " " + hebrew, "(" + hebrew + arabic + ")"}) {
                double sum = 0;
                for (String part : new String[] {hebrew, arabic, both.replace(hebrew, "").replace(arabic, "")}) sum += width(part);
                System.out.println("two scripts are as wide as each: " + (Math.abs(width(both) - sum) < .05));
            }
            Text a = new Text("\u0628\u0628"), b = new Text("\u0628\u0628");
            a.setFont(Font.font("DejaVu Sans", 16));
            b.setFont(Font.font("DejaVu Sans", FontWeight.BOLD, 16));
            System.out.println("two fonts in one word: " + pixels(new TextFlow(a, b)));
        } catch (Throwable e) {
            e.printStackTrace(System.out);
        }
        Platform.exit();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
