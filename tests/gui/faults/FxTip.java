import javafx.application.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.stage.*;
import javafx.util.Duration;
/** A tooltip on a button; "dump" prints what the button saw since the last one. */
public class FxTip extends Application {
  static final StringBuffer LOG = new StringBuffer(); static Button b; static Tooltip t;
  @Override public void start(Stage s) {
    b = new Button("hover"); t = new Tooltip("a tip"); t.setShowDelay(Duration.millis(100)); b.setTooltip(t);
    for (var k : new javafx.event.EventType[] {MouseEvent.MOUSE_ENTERED, MouseEvent.MOUSE_EXITED, MouseEvent.MOUSE_MOVED}) b.addEventHandler((javafx.event.EventType<MouseEvent>) k, e -> LOG.append(e.getEventType().getName()).append((int) e.getX()).append(',').append((int) e.getY()).append(';'));
    t.showingProperty().addListener((o, a, z) -> LOG.append("showing=").append(z).append(';'));
    s.setScene(new Scene(new Pane(b), 240, 140)); s.setX(0); s.setY(0); s.show();
    new Thread(() -> { try { var in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in)); System.out.println("READY"); while (in.readLine() != null) { System.out.println("STATE " + LOG + " at " + (t.isShowing() ? (int) t.getX() + "," + (int) t.getY() : "-")); LOG.setLength(0); } } catch (Exception e) {} }).start();
  }
  public static void main(String[] a) { launch(a); }
}
