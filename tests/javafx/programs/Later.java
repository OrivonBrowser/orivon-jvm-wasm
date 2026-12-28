import java.util.concurrent.*;
import javafx.application.*;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * Work that other threads hand to JavaFX's: first three thousand small pieces, each as the thread is about to sleep or just
 * asleep, then windows, a dialog and, from inside its own loop of events, another.
 */
public class Later extends Application {
    private static final int ROUNDS = 25, PIECES = 3000;
    private final ScheduledExecutorService clock = Executors.newScheduledThreadPool(4);
    private Stage main;

    @Override
    public void start(Stage stage) {
        main = stage;
        stage.setTitle("Later");
        stage.setScene(new Scene(new StackPane(new Label("idle")), 300, 200));
        stage.show();
        clock.execute(this::hand);
    }

    private void hand() {
        long pause = 0;
        for (int i = 0; i < PIECES; i++) {
            CountDownLatch done = new CountDownLatch(1);
            Platform.runLater(done::countDown);
            try {
                if (!done.await(20, TimeUnit.SECONDS)) {
                    System.out.println("piece " + i + " was not run");
                    return;
                }
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            pause = (pause + 7919) % 300_000; // nanoseconds: over the time the thread takes to fall asleep
            for (long until = System.nanoTime() + pause; System.nanoTime() < until; ) Thread.onSpinWait();
        }
        System.out.println("every piece was run");
        ask(1);
    }

    /** Long enough, now and then, for every thread to go to sleep; short enough, now and then, to meet them on the way. */
    private void ask(int round) {
        clock.schedule(() -> Platform.runLater(() -> dialog(round)), round * 37 % 120, TimeUnit.MILLISECONDS);
    }

    private void dialog(int round) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "Round " + round, ButtonType.YES, ButtonType.NO);
        alert.initOwner(main);
        alert.setTitle("Dialog " + round);
        clock.schedule(() -> Platform.runLater(() -> second(round, alert)), round * 53 % 90, TimeUnit.MILLISECONDS);
        alert.showAndWait();
        System.out.println("round " + round);
        if (round < ROUNDS) {
            ask(round + 1);
            return;
        }
        clock.shutdown();
        main.close();
    }

    private void second(int round, Alert alert) {
        Stage stage = new Stage();
        stage.setTitle("Second " + round);
        stage.setScene(new Scene(new StackPane(new Label("second " + round)), 160, 90));
        stage.setX(5);
        stage.setY(5);
        stage.setOnHidden((e) -> alert.close());
        stage.initOwner(alert.getDialogPane().getScene().getWindow());
        stage.show();
    }
}
