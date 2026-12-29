import javafx.application.*;
import javafx.scene.*;
import javafx.scene.layout.*;
import javafx.stage.*;
/** Where the scene says it is, before and after another scene is set on a showing stage. */
public class FxIns extends Application {
  static String at(Stage s) { Scene c = s.getScene(); var p = c.getRoot().localToScreen(0, 0); return "scene=" + c.getX() + "," + c.getY() + " stage=" + s.getX() + "," + s.getY() + " origin=" + p.getX() + "," + p.getY() + " size=" + s.getWidth() + "x" + s.getHeight() + " scene " + c.getWidth() + "x" + c.getHeight(); }
  @Override public void start(Stage s) {
    s.setScene(new Scene(new Pane(), 200, 100)); s.setX(10); s.setY(10); s.show();
    new Thread(() -> { try { Thread.sleep(1500); Platform.runLater(() -> System.out.println("first " + at(s))); Thread.sleep(200);
        Platform.runLater(() -> s.setScene(new Scene(new Pane(), 200, 100))); Thread.sleep(1500); Platform.runLater(() -> System.out.println("second " + at(s))); Thread.sleep(300); System.exit(0); } catch (Exception e) {} }).start();
  }
  public static void main(String[] a) { launch(a); }
}
