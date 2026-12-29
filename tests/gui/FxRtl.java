import javafx.application.*;
import javafx.scene.*;
import javafx.scene.text.*;
import javafx.stage.Stage;
/** Two scripts from right to left in one text, in the default font and in a named one: how wide, and where each caret stands. */
public class FxRtl extends Application {
  @Override public void start(Stage s) {
    for (Font f : new Font[] {Font.getDefault(), Font.font("DejaVu Sans", 13), Font.font("System", 16), Font.font("DejaVu Sans", 16)})
      for (String t : new String[] {"\u05e9\u05dc\u05d5\u05dd \u0645\u0631\u062d\u0628\u0627", "\u0645\u0631\u062d\u0628\u0627", "\u0645\u0631\u062d\u0628\u0627 \u05e9\u05dc\u05d5\u05dd"}) {
        Text x = new Text(t); x.setFont(f); StringBuilder b = new StringBuilder();
        for (int i = 0; i <= t.length(); i++) for (var e : x.caretShape(i, true)) if (e instanceof javafx.scene.shape.MoveTo m) b.append(' ').append(Math.round(m.getX() * 100) / 100.0);
        System.out.println(f.getName() + " " + f.getSize() + " " + x.getLayoutBounds().getWidth() + b);
      }
    Platform.exit();
  }
  public static void main(String[] a) { launch(a); }
}
