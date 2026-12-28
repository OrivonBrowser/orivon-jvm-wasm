import javafx.application.*;
import javafx.geometry.Point2D;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.scene.robot.Robot;
import javafx.scene.shape.Box;
import javafx.stage.Stage;

/** JavaFX's robot, dragging within the program, and what a page has not. */
public class Limits extends Application {
    @Override
    public void start(Stage stage) {
        Label from = new Label("drag me"), to = new Label("drop here");
        from.setOnDragDetected((e) -> {
            ClipboardContent content = new ClipboardContent();
            content.putString("carried");
            from.startDragAndDrop(TransferMode.COPY).setContent(content);
            e.consume();
        });
        from.setOnDragDone((e) -> System.out.println("done " + e.getTransferMode()));
        to.setOnDragOver((e) -> e.acceptTransferModes(TransferMode.COPY));
        to.setOnDragDropped((e) -> {
            System.out.println("dropped " + e.getDragboard().getString());
            e.setDropCompleted(true);
        });
        Button button = new Button("By robot");
        button.setOnAction((e) -> System.out.println("pressed"));
        VBox box = new VBox(20, from, to, button, new Box(40, 40, 40));
        stage.setTitle("Limits");
        stage.setScene(new Scene(box, 240, 260));
        stage.setX(50);
        stage.setY(40);
        stage.setOnShown((e) -> Platform.runLater(() -> {
            System.out.println("3D " + Platform.isSupported(ConditionalFeature.SCENE3D));
            try {
                getHostServices().showDocument("http://localhost/");
                System.out.println("document shown");
            } catch (Throwable t) {
                System.out.println("document " + t.getClass().getName());
            }
            Robot robot = new Robot();
            Point2D at = button.localToScreen(20, 10);
            robot.mouseMove(at);
            robot.mouseClick(MouseButton.PRIMARY);
            System.out.println("robot at " + robot.getMousePosition().equals(at));
        }));
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
