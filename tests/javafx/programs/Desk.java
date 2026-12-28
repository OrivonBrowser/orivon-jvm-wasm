import java.util.*;
import javafx.animation.*;
import javafx.application.Application;
import javafx.collections.*;
import javafx.beans.property.*;
import javafx.fxml.*;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.effect.*;
import javafx.scene.layout.*;
import javafx.scene.paint.*;
import javafx.scene.shape.*;
import javafx.scene.text.*;
import javafx.stage.Stage;
import javafx.util.Duration;

/** Controls, a table, a chart, a style sheet, a form of FXML, an animation and a dialog, one tab each. */
public class Desk extends Application {
    public record Fruit(String name, int count) { }

    private Tab tab(String name, Node content) {
        Tab tab = new Tab(name, content);
        tab.setClosable(false);
        return tab;
    }

    private Node controls() {
        TextField name = new TextField();
        name.setPromptText("a name");
        ListView<String> list = new ListView<>(FXCollections.observableArrayList("apple", "banana", "cherry"));
        list.setPrefHeight(120);
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> System.out.println("selected " + now));
        Button add = new Button("Add");
        add.setDefaultButton(true);
        add.setOnAction((e) -> {
            list.getItems().add(name.getText());
            System.out.println("added " + name.getText());
        });
        ChoiceBox<String> size = new ChoiceBox<>(FXCollections.observableArrayList("small", "large"));
        size.setValue("small");
        CheckBox ripe = new CheckBox("Ripe");
        ripe.setOnAction((e) -> System.out.println("ripe " + ripe.isSelected()));
        Slider slider = new Slider(0, 100, 40);
        slider.setShowTickMarks(true);
        slider.setShowTickLabels(true);
        ProgressBar bar = new ProgressBar();
        bar.progressProperty().bind(slider.valueProperty().divide(100));
        VBox box = new VBox(10, new HBox(8, name, add), list, new HBox(8, size, ripe), slider, bar);
        box.setPadding(new Insets(12));
        return box;
    }

    private Node table() {
        TableView<Fruit> table = new TableView<>();
        TableColumn<Fruit, String> name = new TableColumn<>("Name");
        name.setCellValueFactory((c) -> new SimpleStringProperty(c.getValue().name()));
        name.setPrefWidth(160);
        TableColumn<Fruit, Number> count = new TableColumn<>("Count");
        count.setCellValueFactory((c) -> new SimpleIntegerProperty(c.getValue().count()));
        table.getColumns().addAll(List.of(name, count));
        for (int i = 0; i < 200; i++) table.getItems().add(new Fruit("fruit " + i, i * 37 % 101));
        table.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> System.out.println("row " + now));
        return table;
    }

    private Node chart() {
        NumberAxis x = new NumberAxis(0, 10, 2), y = new NumberAxis(0, 100, 20);
        LineChart<Number, Number> chart = new LineChart<>(x, y);
        chart.setAnimated(false);
        chart.setTitle("Squares");
        XYChart.Series<Number, Number> series = new XYChart.Series<>();
        series.setName("n*n");
        for (int i = 0; i <= 10; i++) series.getData().add(new XYChart.Data<>(i, i * i));
        chart.getData().add(series);
        return chart;
    }

    private Node drawing() {
        Rectangle square = new Rectangle(30, 30, 120, 80);
        square.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE, new Stop(0, Color.GOLD), new Stop(1, Color.CRIMSON)));
        square.setArcWidth(30);
        square.setArcHeight(30);
        square.setEffect(new DropShadow(15, 6, 6, Color.gray(0.2)));
        Circle circle = new Circle(250, 80, 45, Color.web("#3080d0"));
        circle.setEffect(new GaussianBlur(9));
        Text text = new Text(30, 180, "Turned \u00e9 \u0416");
        text.setFont(Font.font("SansSerif", FontWeight.BOLD, 28));
        text.setRotate(-8);
        text.setFill(Color.DARKGREEN);
        SVGPath star = new SVGPath();
        star.setContent("M 220 150 L 235 190 L 278 190 L 243 215 L 256 256 L 220 231 L 184 256 L 197 215 L 162 190 L 205 190 Z");
        star.setStroke(Color.BLACK);
        star.setFill(Color.ORANGE);
        return new Pane(square, circle, text, star);
    }

    private Node animation() {
        Circle ball = new Circle(40, 60, 20, Color.SEAGREEN);
        Pane pane = new Pane(ball);
        Button go = new Button("Go");
        go.setLayoutX(20);
        go.setLayoutY(120);
        go.setOnAction((e) -> {
            TranslateTransition move = new TranslateTransition(Duration.millis(600), ball);
            move.setToX(200);
            int[] frames = {0};
            AnimationTimer count = new AnimationTimer() {
                @Override
                public void handle(long now) { frames[0]++; }
            };
            count.start();
            move.setOnFinished((f) -> {
                count.stop();
                System.out.println("moved " + (frames[0] > 3));
                System.err.println("pictures in 600 ms: " + frames[0]);
            });
            move.play();
        });
        pane.getChildren().add(go);
        return pane;
    }

    public static class Form {
        @FXML private TextField first;
        @FXML private Label said;

        @FXML
        private void greet() {
            said.setText("Hello, " + first.getText());
            System.out.println(said.getText());
        }
    }

    private Node fxml() throws Exception {
        FXMLLoader loader = new FXMLLoader(Desk.class.getResource("/form.fxml"));
        return loader.load();
    }

    private Node dialogs() {
        Button ask = new Button("Ask");
        ask.setOnAction((e) -> {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "Is it so?", ButtonType.YES, ButtonType.NO);
            alert.setTitle("Question");
            System.out.println("answer " + alert.showAndWait().map(ButtonType::getText).orElse("none"));
        });
        MenuButton more = new MenuButton("More", null, new MenuItem("One"), new MenuItem("Two"));
        more.getItems().get(1).setOnAction((e) -> System.out.println("two"));
        HBox box = new HBox(10, ask, more);
        box.setPadding(new Insets(12));
        return box;
    }

    @Override
    public void start(Stage stage) throws Exception {
        TabPane tabs = new TabPane(tab("Controls", controls()), tab("Table", table()), tab("Chart", chart()),
            tab("Drawing", drawing()), tab("Animation", animation()), tab("FXML", fxml()), tab("Dialogs", dialogs()));
        Scene scene = new Scene(tabs, 480, 360);
        scene.getStylesheets().add(Desk.class.getResource("/desk.css").toExternalForm());
        stage.setTitle("Desk");
        stage.setScene(scene);
        stage.setX(40);
        stage.setY(30);
        stage.setOnHidden((e) -> System.out.println("hidden"));
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
        System.out.println("launch returned");
    }
}
