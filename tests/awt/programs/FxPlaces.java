import java.awt.Point;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.robot.Robot;
import javafx.stage.Stage;
import javafx.util.Duration;

/** JavaFX's places on the screen: of a scene put on a stage that is shown, of the list that opens below a box, of a tooltip under a moving mouse. */
public class FxPlaces extends Application {
    private Stage stage;
    private Button button;
    private Tooltip tip;
    private ComboBox<String> box;
    private String seen = "";

    /** Runs it on JavaFX's thread and waits. */
    static void on(Runnable what) {
        var done = new java.util.concurrent.CountDownLatch(1);
        Platform.runLater(() -> { try { what.run(); } finally { done.countDown(); } });
        try {
            done.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    static void rest(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The scene has a frame round it here and none on a bare X server: held is only that all agree. */
    private void agree(String what) {
        Scene s = stage.getScene();
        Point real = new Point((int) (stage.getX() + (stage.getWidth() - s.getWidth()) / 2), (int) (stage.getY() + stage.getHeight() - s.getHeight() - (stage.getWidth() - s.getWidth()) / 2));
        Bounds root = s.getRoot().localToScreen(s.getRoot().getLayoutBounds());
        Hands.say(what + ": the scene is where its window has it " + (real.x == (int) (stage.getX() + s.getX()) && real.y == (int) (stage.getY() + s.getY()))
            + ", its root " + (real.x == (int) root.getMinX() && real.y == (int) root.getMinY()) + ", " + s.getWidth() + "x" + s.getHeight());
    }

    private static Point at(Node node, double x, double y) {
        Bounds[] b = new Bounds[1];
        on(() -> b[0] = node.localToScreen(node.getLayoutBounds()));
        return new Point((int) (b[0].getMinX() + b[0].getWidth() * x), (int) (b[0].getMinY() + b[0].getHeight() * y));
    }

    private Scene scene() {
        button = new Button("hover");
        button.setPrefSize(120, 60);
        tip = new Tooltip("a tip");
        tip.setShowDelay(Duration.millis(200));
        button.setTooltip(tip);
        button.addEventHandler(MouseEvent.MOUSE_ENTERED, (e) -> seen += "entered;");
        button.addEventHandler(MouseEvent.MOUSE_EXITED, (e) -> seen += "exited;");
        button.addEventHandler(MouseEvent.MOUSE_PRESSED, (e) -> seen += "pressed " + e.getButton() + " back=" + e.isBackButtonDown() + " forward=" + e.isForwardButtonDown() + ";");
        box = new ComboBox<>();
        box.getItems().addAll("one", "two", "three");
        box.relocate(20, 120);
        return new Scene(new Pane(button, box), 300, 200);
    }

    /** What java.awt.Robot calls the fourth and fifth button is another one to JavaFX on X11. */
    private void extra(int number, MouseButton button) {
        if (Boolean.getBoolean("hands")) {
            Hands.press(number);
            Hands.release(number);
            return;
        }
        on(() -> {
            Robot robot = new Robot();
            robot.mousePress(button);
            robot.mouseRelease(button);
        });
        rest(500);
    }

    private void tell(String what) {
        on(() -> {
            Hands.say(what + ": " + seen + " tip=" + tip.isShowing());
            seen = "";
        });
    }

    private void play() {
        rest(1500);
        on(() -> agree("first"));
        on(() -> stage.setScene(scene()));
        rest(1000);
        on(() -> agree("another scene"));
        on(() -> stage.setScene(new Scene(new Pane(), 260, 180)));
        rest(500);
        on(() -> agree("a smaller one"));
        on(() -> stage.setScene(scene()));
        rest(1000);

        Hands.click(at(box, .9, .5), 1);
        on(() -> {
            var popup = javafx.stage.Window.getWindows().stream().filter((w) -> w != stage).findFirst().orElse(null);
            Bounds b = box.localToScreen(box.getLayoutBounds());
            // The popup has room for its shadow around the list.
            Hands.say("the list is open: " + box.isShowing() + ", below its box: " + (popup != null && Math.abs(popup.getY() + ((javafx.stage.PopupWindow) popup).getScene().getRoot().getLayoutBounds().getMinY() - b.getMaxY()) < 30));
        });
        Point row = at(box, .3, .5);
        Hands.click(new Point(row.x, row.y + 50), 1);
        on(() -> Hands.say("chosen: " + box.getValue()));

        Point p = at(button, .3, .3);
        Hands.move(p);
        rest(800);
        tell("over the button");
        for (int i = 1; i <= 6; i++) {
            Hands.move(new Point(p.x + 2 * i, p.y + i));
            tell("moved by " + 2 * i + "," + i);
        }
        Hands.press(1);
        Hands.release(1);
        extra(4, MouseButton.BACK);
        extra(5, MouseButton.FORWARD);
        tell("pressed");
        Hands.move(at(box, .3, 1.8));
        rest(800);
        tell("away");
        System.exit(0);
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        stage.setScene(new Scene(new Pane(), 300, 200));
        stage.setX(50);
        stage.setY(50);
        stage.show();
        Thread t = new Thread(() -> {
            try {
                play();
            } catch (Throwable e) {
                e.printStackTrace(System.out);
                System.exit(1);
            }
        });
        t.start();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
