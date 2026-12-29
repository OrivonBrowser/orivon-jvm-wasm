import javafx.application.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.control.cell.*;
import javafx.scene.chart.*;
import javafx.scene.layout.*;
import javafx.scene.shape.*;
import javafx.scene.paint.*;
import javafx.scene.effect.*;
import javafx.scene.text.*;
import javafx.scene.canvas.*;
import javafx.scene.image.*;
import javafx.scene.transform.*;
import javafx.scene.input.*;
import javafx.scene.robot.Robot;
import javafx.stage.*;
import javafx.collections.*;
import javafx.beans.property.*;
import javafx.animation.*;
import javafx.fxml.FXMLLoader;
import javafx.geometry.*;
import javafx.util.Duration;
import java.io.*;
import java.util.*;
import java.util.function.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;

/** Every JavaFX control, chart, shape, effect and transition, driven by lines on standard input. */
public class Fx extends Application {
  static final class Item { Supplier<Node> make; Supplier<String> state; String[] acts; int w = 240, h = 140; }
  static final LinkedHashMap<String, Item> ITEMS = new LinkedHashMap<>();
  static final StringBuilder LOG = new StringBuilder();
  static void log(String s) { LOG.append(s).append(';'); }
  static <T extends Node> Item add(String name, Supplier<T> make, Function<T, String> state, String... acts) {
    Item it = new Item(); Object[] made = new Object[1];
    it.make = () -> { T n = make.get(); made[0] = n; return n; };
    @SuppressWarnings("unchecked") Supplier<String> st = () -> state.apply((T) made[0]); it.state = st; it.acts = acts; ITEMS.put(name, it); return it;
  }
  static VBox box(Node... n) { VBox b = new VBox(4, n); b.setPadding(new Insets(4)); return b; }
  static ObservableList<String> strs(int n) { ObservableList<String> l = FXCollections.observableArrayList(); for (int i = 0; i < n; i++) l.add("item " + i); return l; }
  public static class Row { final SimpleStringProperty name; final SimpleIntegerProperty qty; final SimpleBooleanProperty ok; Row(String n, int q, boolean o) { name = new SimpleStringProperty(n); qty = new SimpleIntegerProperty(q); ok = new SimpleBooleanProperty(o); } public StringProperty nameProperty() { return name; } public IntegerProperty qtyProperty() { return qty; } public BooleanProperty okProperty() { return ok; } public String toString() { return name.get() + ":" + qty.get() + ":" + ok.get(); } }

  static void items() {
    add("Button", () -> { Button b = new Button("_Press"); b.setOnAction(e -> log("action")); return b; }, b -> "" + b.isFocused(), "c:.5,.5", "k:SPACE", "k:alt P");
    add("ToggleButton", () -> new ToggleButton("Toggle"), b -> "" + b.isSelected(), "c:.5,.5");
    add("CheckBox", () -> { CheckBox c = new CheckBox("check"); c.setAllowIndeterminate(true); return c; }, c -> c.isSelected() + " " + c.isIndeterminate(), "c:.1,.5", "c:.1,.5");
    add("RadioButton", () -> { ToggleGroup g = new ToggleGroup(); RadioButton a = new RadioButton("one"), b = new RadioButton("two"); a.setToggleGroup(g); b.setToggleGroup(g); a.setSelected(true); return box(a, b); }, b -> "" + ((RadioButton) b.getChildren().get(1)).isSelected(), "c:.07,.3");
    add("Label", () -> { Label l = new Label("A label with a long text that will be cut off with dots at the end of it and more"); return l; }, l -> "ok");
    add("Hyperlink", () -> { Hyperlink h = new Hyperlink("link"); h.setOnAction(e -> log("link")); return h; }, h -> "" + h.isVisited(), "c:.1,.5");
    add("MenuButton", () -> { MenuItem a = new MenuItem("First"), b = new MenuItem("Second"); a.setOnAction(e -> log("first")); b.setOnAction(e -> log("second")); return new MenuButton("Menu", null, a, b); }, b -> "" + b.isShowing(), "c:.5,.5", "k:DOWN", "k:ENTER");
    add("SplitMenuButton", () -> { SplitMenuButton s = new SplitMenuButton(new MenuItem("x")); s.setText("Split"); s.setOnAction(e -> log("split")); return s; }, s -> "" + s.isShowing(), "c:.3,.5", "c:.9,.5", "k:ESCAPE");
    add("TextField", () -> { TextField t = new TextField("hello"); t.setOnAction(e -> log("enter")); return box(t); }, b -> { TextField t = (TextField) b.getChildren().get(0); return t.getText() + " " + t.getCaretPosition() + " sel=" + t.getSelectedText(); }, "c:.5,.1", "k:END", "t: world", "k:ENTER", "k:ctrl A", "dc:.1,.1");
    add("PasswordField", () -> box(new PasswordField()), b -> ((PasswordField) b.getChildren().get(0)).getText(), "c:.5,.1", "t:secret");
    add("TextArea", () -> new TextArea("first line\nsecond line\nthird"), t -> t.getText().replace("\n", "|") + " " + t.getCaretPosition(), "c:.3,.1", "k:HOME", "t:x", "k:DOWN", "k:END", "t:y", "k:ENTER", "t:z", "k:BACK_SPACE");
    add("ComboBox", () -> { ComboBox<String> c = new ComboBox<>(FXCollections.observableArrayList("alpha", "beta", "gamma")); c.setValue("alpha"); c.setOnAction(e -> log("sel " + c.getValue())); return box(c); }, b -> "" + ((ComboBox<?>) b.getChildren().get(0)).getValue(), "c:.15,.1", "k:DOWN", "k:ENTER");
    add("ComboBoxEditable", () -> { ComboBox<String> c = new ComboBox<>(FXCollections.observableArrayList("one", "two")); c.setEditable(true); return box(c); }, b -> "" + ((ComboBox<?>) b.getChildren().get(0)).getValue(), "c:.2,.1", "t:mine", "k:ENTER");
    add("ChoiceBox", () -> { ChoiceBox<String> c = new ChoiceBox<>(FXCollections.observableArrayList("red", "green")); c.setValue("red"); return box(c); }, b -> "" + ((ChoiceBox<?>) b.getChildren().get(0)).getValue(), "c:.15,.1", "k:DOWN", "k:ENTER");
    add("ListView", () -> { ListView<String> l = new ListView<>(strs(30)); l.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE); return l; }, l -> "" + l.getSelectionModel().getSelectedIndices(), "c:.3,.1", "k:shift DOWN", "k:shift DOWN", "w:.5,.5,3", "c:.3,.5");
    add("TreeView", () -> { TreeItem<String> r = new TreeItem<>("root"), a = new TreeItem<>("branch"); a.getChildren().add(new TreeItem<>("inner")); r.getChildren().add(a); r.getChildren().add(new TreeItem<>("leaf")); r.setExpanded(true); return new TreeView<>(r); }, t -> t.getExpandedItemCount() + " " + t.getSelectionModel().getSelectedIndex(), "c:.3,.25", "k:RIGHT", "k:DOWN", "k:DOWN", "k:LEFT");
    add("TableView", () -> { TableView<Row> t = new TableView<>(FXCollections.observableArrayList(new Row("pear", 3, true), new Row("apple", 10, false), new Row("fig", 1, true))); TableColumn<Row, String> n = new TableColumn<>("Name"); n.setCellValueFactory(c -> c.getValue().nameProperty()); n.setCellFactory(TextFieldTableCell.forTableColumn()); TableColumn<Row, Number> q = new TableColumn<>("Qty"); q.setCellValueFactory(c -> c.getValue().qtyProperty()); TableColumn<Row, Boolean> o = new TableColumn<>("Ok"); o.setCellValueFactory(c -> c.getValue().okProperty()); o.setCellFactory(CheckBoxTableCell.forTableColumn(o)); t.getColumns().add(n); t.getColumns().add(q); t.getColumns().add(o); t.setEditable(true); return t; }, t -> "" + t.getItems(), "c:.15,.1", "dc:.15,.3", "k:ctrl A", "t:kiwi", "k:ENTER", "c:.15,.1", "c:.8,.3").w = 260;
    add("TreeTableView", () -> { TreeItem<Row> r = new TreeItem<>(new Row("root", 0, false)); r.setExpanded(false); r.getChildren().add(new TreeItem<>(new Row("kid", 2, true))); TreeTableView<Row> t = new TreeTableView<>(r); TreeTableColumn<Row, String> n = new TreeTableColumn<>("Name"); n.setCellValueFactory(c -> c.getValue().getValue().nameProperty()); TreeTableColumn<Row, Number> q = new TreeTableColumn<>("Qty"); q.setCellValueFactory(c -> c.getValue().getValue().qtyProperty()); t.getColumns().add(n); t.getColumns().add(q); return t; }, t -> t.getExpandedItemCount() + " " + t.getSelectionModel().getSelectedIndex(), "c:.3,.3", "k:RIGHT", "k:DOWN");
    add("Slider", () -> { Slider s = new Slider(0, 100, 30); s.setShowTickMarks(true); s.setShowTickLabels(true); s.setMajorTickUnit(25); return box(s); }, b -> "" + Math.round(((Slider) b.getChildren().get(0)).getValue()), "c:.5,.1", "k:RIGHT", "k:END", "k:HOME", "d:.05,.1>.9,.1");
    add("Spinner", () -> box(new Spinner<Integer>(0, 100, 5)), b -> "" + ((Spinner<?>) b.getChildren().get(0)).getValue(), "c:.2,.1", "k:UP", "k:UP", "k:DOWN");
    add("ScrollBar", () -> { ScrollBar s = new ScrollBar(); s.setMax(100); s.setValue(10); return box(s); }, b -> "" + Math.round(((ScrollBar) b.getChildren().get(0)).getValue()), "c:.9,.1", "c:.6,.1");
    add("ScrollPane", () -> { javafx.scene.shape.Rectangle r = new javafx.scene.shape.Rectangle(600, 600, new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE, new Stop(0, Color.RED), new Stop(1, Color.BLUE))); return new ScrollPane(r); }, s -> Math.round(s.getVvalue() * 100) + " " + Math.round(s.getHvalue() * 100), "w:.5,.5,3", "w:.5,.5,-1");
    add("ProgressBar", () -> box(new ProgressBar(0.4), new ProgressIndicator(0.7)), b -> "ok");
    add("Separator", () -> box(new Label("above"), new Separator(), new Label("below")), b -> "ok");
    add("TabPane", () -> { TabPane t = new TabPane(new Tab("One", new Label("first")), new Tab("Two", new Label("second"))); return t; }, t -> "" + t.getSelectionModel().getSelectedIndex() + " " + t.getTabs().size(), "c:.3,.1", "k:RIGHT");
    add("Accordion", () -> new Accordion(new TitledPane("A", new Label("in a")), new TitledPane("B", new Label("in b"))), a -> "" + (a.getExpandedPane() == null ? null : a.getExpandedPane().getText()), "c:.5,.25", "k:SPACE");
    add("SplitPane", () -> { SplitPane s = new SplitPane(new Label("left"), new Label("right")); return s; }, s -> "" + Math.round(s.getDividerPositions()[0] * 100), "d:.5,.5>.8,.5");
    add("ToolBar", () -> { Button b = new Button("New"); b.setOnAction(e -> log("new")); return box(new ToolBar(b, new Separator(), new Button("Open"))); }, b -> "ok", "c:.1,.15");
    add("MenuBar", () -> { Menu f = new Menu("_File"); MenuItem o = new MenuItem("Open"); o.setAccelerator(KeyCombination.keyCombination("Ctrl+O")); o.setOnAction(e -> log("open")); CheckMenuItem c = new CheckMenuItem("Check"); c.setOnAction(e -> log("check " + c.isSelected())); Menu s = new Menu("More"); MenuItem d = new MenuItem("Deep"); d.setOnAction(e -> log("deep")); s.getItems().add(d); f.getItems().addAll(o, c, new RadioMenuItem("Radio"), new SeparatorMenuItem(), s); return box(new MenuBar(f, new Menu("Edit"))); }, b -> "ok", "c:.1,.1", "c:.2,.3", "k:ctrl O", "c:.1,.1", "k:DOWN", "k:DOWN", "k:ENTER", "c:.1,.1", "k:ESCAPE").h = 200;
    add("ContextMenu", () -> { Label l = new Label("right click"); ContextMenu m = new ContextMenu(); MenuItem a = new MenuItem("Cut"); a.setOnAction(e -> log("cut")); m.getItems().add(a); l.setContextMenu(m); return box(l); }, b -> "ok", "rc:.15,.1", "k:DOWN", "k:ENTER");
    add("Tooltip", () -> { Button b = new Button("hover"); Tooltip t = new Tooltip("a tip"); t.setShowDelay(Duration.millis(100)); b.setTooltip(t); return box(b); }, b -> "" + ((Button) b.getChildren().get(0)).getTooltip().isShowing(), "m:.1,.1", "s:700");
    add("DatePicker", () -> { DatePicker d = new DatePicker(java.time.LocalDate.of(2026, 3, 15)); d.setOnAction(e -> log("date " + d.getValue())); return box(d); }, b -> "" + ((DatePicker) b.getChildren().get(0)).getValue(), "c:.66,.1", "k:RIGHT", "k:ENTER").h = 280;
    add("ColorPicker", () -> { ColorPicker c = new ColorPicker(Color.ORANGE); return box(c); }, b -> "" + ((ColorPicker) b.getChildren().get(0)).getValue(), "c:.3,.1", "k:RIGHT", "k:ENTER").h = 300;
    add("Pagination", () -> { Pagination p = new Pagination(5); p.setPageFactory(i -> new Label("page " + i)); return p; }, p -> "" + p.getCurrentPageIndex(), "c:.6,.85");
    add("Dialog", () -> { Button b = new Button("alert"); b.setOnAction(e -> { Alert a = new Alert(Alert.AlertType.CONFIRMATION, "Sure?"); a.initOwner(b.getScene().getWindow()); a.setX(20); a.setY(20); log("result " + a.showAndWait().map(x -> x.getText()).orElse("none")); }); return box(b); }, b -> "ok", "c:.1,.1", "s:900", "k:ENTER", "s:600");
    add("TextInputDialog", () -> { Button b = new Button("ask"); b.setOnAction(e -> { TextInputDialog a = new TextInputDialog("x"); log("result " + a.showAndWait().orElse("none")); }); return box(b); }, b -> "ok", "c:.1,.1", "s:900", "t:abc", "k:ENTER", "s:600");
    add("LineChart", () -> { LineChart<Number, Number> c = new LineChart<>(new NumberAxis(), new NumberAxis()); c.setAnimated(false); XYChart.Series<Number, Number> s = new XYChart.Series<>(); s.setName("s"); for (int i = 0; i < 8; i++) s.getData().add(new XYChart.Data<>(i, (i * i) % 11)); c.getData().add(s); c.setTitle("Line"); return c; }, c -> "ok").w = 320;
    add("AreaChart", () -> { AreaChart<String, Number> c = new AreaChart<>(new CategoryAxis(), new NumberAxis()); c.setAnimated(false); XYChart.Series<String, Number> s = new XYChart.Series<>(); for (String k : new String[] {"a", "b", "c", "d"}) s.getData().add(new XYChart.Data<>(k, k.charAt(0) % 7)); c.getData().add(s); return c; }, c -> "ok").w = 320;
    add("StackedAreaChart", () -> { StackedAreaChart<Number, Number> c = new StackedAreaChart<>(new NumberAxis(), new NumberAxis()); c.setAnimated(false); for (int k = 0; k < 2; k++) { XYChart.Series<Number, Number> s = new XYChart.Series<>(); for (int i = 0; i < 6; i++) s.getData().add(new XYChart.Data<>(i, i + k)); c.getData().add(s); } return c; }, c -> "ok").w = 320;
    add("BarChart", () -> { BarChart<String, Number> c = new BarChart<>(new CategoryAxis(), new NumberAxis()); c.setAnimated(false); for (int k = 0; k < 2; k++) { XYChart.Series<String, Number> s = new XYChart.Series<>(); s.setName("s" + k); for (String n : new String[] {"a", "b", "c"}) s.getData().add(new XYChart.Data<>(n, n.charAt(0) % 5 + k)); c.getData().add(s); } return c; }, c -> "ok").w = 320;
    add("StackedBarChart", () -> { CategoryAxis x = new CategoryAxis(); StackedBarChart<String, Number> c = new StackedBarChart<>(x, new NumberAxis()); c.setAnimated(false); for (int k = 0; k < 2; k++) { XYChart.Series<String, Number> s = new XYChart.Series<>(); for (String n : new String[] {"a", "b"}) s.getData().add(new XYChart.Data<>(n, 3 + k)); c.getData().add(s); } return c; }, c -> "ok").w = 320;
    add("PieChart", () -> { PieChart p = new PieChart(FXCollections.observableArrayList(new PieChart.Data("a", 30), new PieChart.Data("b", 50), new PieChart.Data("c", 20))); p.setAnimated(false); return p; }, c -> "ok").w = 320;
    add("ScatterChart", () -> { ScatterChart<Number, Number> c = new ScatterChart<>(new NumberAxis(), new NumberAxis()); c.setAnimated(false); XYChart.Series<Number, Number> s = new XYChart.Series<>(); for (int i = 0; i < 9; i++) s.getData().add(new XYChart.Data<>(i, (i * 7) % 9)); c.getData().add(s); return c; }, c -> "ok").w = 320;
    add("BubbleChart", () -> { BubbleChart<Number, Number> c = new BubbleChart<>(new NumberAxis(0, 10, 1), new NumberAxis(0, 10, 1)); c.setAnimated(false); XYChart.Series<Number, Number> s = new XYChart.Series<>(); for (int i = 1; i < 6; i++) s.getData().add(new XYChart.Data<>(i * 1.5, (i * 3) % 9, i * .2)); c.getData().add(s); return c; }, c -> "ok").w = 320;
    add("Shapes", () -> { javafx.scene.shape.Path p = new javafx.scene.shape.Path(new MoveTo(150, 80), new CubicCurveTo(170, 20, 220, 120, 230, 60), new ArcTo(20, 20, 0, 200, 100, false, true), new ClosePath()); p.setFill(Color.PLUM); SVGPath sv = new SVGPath(); sv.setContent("M10 90 Q 40 60 70 90 T 130 90 Z"); Line l = new Line(5, 5, 100, 40); l.getStrokeDashArray().addAll(6d, 4d); l.setStrokeWidth(4); l.setStrokeLineCap(StrokeLineCap.ROUND); Group g = new Group(new javafx.scene.shape.Rectangle(5, 45, 40, 25), new Circle(80, 60, 18, Color.TEAL), new Ellipse(130, 25, 30, 15), new Arc(180, 30, 25, 25, 30, 250), new Polygon(10, 110, 30, 130, 0, 135), new Polyline(50, 130, 70, 110, 90, 130), new QuadCurve(100, 130, 130, 90, 160, 130), l, p, sv, javafx.scene.shape.Shape.subtract(new Circle(200, 125, 14), new Circle(206, 122, 9))); return new Pane(g); }, p -> "ok");
    add("Text", () -> { Text a = new Text("Plain text \u00e9\u03bb\u0436"); Text b = new Text("Bold "); b.setFont(Font.font("System", FontWeight.BOLD, 18)); Text c = new Text("serif italic "); c.setFont(Font.font("Serif", FontPosture.ITALIC, 16)); c.setFill(Color.BLUE); Text d = new Text("struck"); d.setStrikethrough(true); d.setUnderline(true); Text e = new Text("\u05e9\u05dc\u05d5\u05dd \u0645\u0631\u062d\u0628\u0627"); Text f = new Text("outline"); f.setFont(Font.font(30)); f.setFill(null); f.setStroke(Color.RED); Text g = new Text("LCD subpixel"); g.setFontSmoothingType(FontSmoothingType.LCD); return box(a, new TextFlow(b, c, d), e, f, g); }, p -> "ok");
    add("Effects", () -> { FlowPane f = new FlowPane(6, 6); Effect[] es = {new DropShadow(8, 4, 4, Color.GRAY), new InnerShadow(8, Color.BLACK), new GaussianBlur(5), new BoxBlur(4, 4, 2), new MotionBlur(20, 6), new Bloom(.2), new Glow(.8), new SepiaTone(.8), new ColorAdjust(.4, .2, .1, .2), new Reflection(), new PerspectiveTransform(0, 5, 30, 0, 30, 30, 0, 25), new Lighting(new javafx.scene.effect.Light.Distant(45, 45, Color.WHITE)), new DisplacementMap(), new ImageInput(null, 0, 0), new Blend(BlendMode.MULTIPLY, null, new ColorInput(0, 0, 15, 15, Color.CYAN)), new Shadow(4, Color.GREEN)}; int i = 0; for (Effect e : es) { Text t = new Text("Fx" + i++); t.setFont(Font.font("System", FontWeight.BOLD, 22)); t.setFill(Color.ORANGE); t.setEffect(e); f.getChildren().add(t); } return f; }, p -> "ok").h = 180;
    add("BlendModes", () -> { FlowPane f = new FlowPane(4, 4); for (BlendMode m : BlendMode.values()) { Circle a = new Circle(12, 12, 12, Color.CORNFLOWERBLUE), b = new Circle(22, 12, 12, Color.ORANGE); b.setBlendMode(m); Group g = new Group(a, b); g.setBlendMode(BlendMode.SRC_OVER); f.getChildren().add(g); } return f; }, p -> "ok");
    add("Canvas", () -> { Canvas c = new Canvas(240, 140); GraphicsContext g = c.getGraphicsContext2D(); g.setFill(new RadialGradient(0, 0, .3, .3, .7, true, CycleMethod.NO_CYCLE, new Stop(0, Color.WHITE), new Stop(1, Color.NAVY))); g.fillOval(5, 5, 60, 60); g.setStroke(Color.RED); g.setLineWidth(3); g.setLineDashes(8, 4); g.strokeRect(75, 5, 60, 40); g.setLineDashes(null); g.beginPath(); g.moveTo(5, 130); g.bezierCurveTo(40, 40, 90, 150, 140, 90); g.arcTo(200, 90, 200, 140, 30); g.stroke(); g.setFill(Color.BLACK); g.setFont(Font.font("Serif", 18)); g.fillText("canvas text", 70, 70); g.strokeText("stroked", 160, 30); g.save(); g.translate(190, 90); g.rotate(30); g.setGlobalAlpha(.5); g.fillRect(-20, -10, 40, 20); g.restore(); WritableImage w = new WritableImage(20, 20); for (int x = 0; x < 20; x++) for (int y = 0; y < 20; y++) w.getPixelWriter().setArgb(x, y, 0xff000000 | x * 12 << 16 | y * 12 << 8); g.drawImage(w, 200, 10); g.setEffect(new GaussianBlur(3)); g.fillText("blur", 180, 130); return c; }, p -> "ok");
    add("Transforms", () -> { javafx.scene.shape.Rectangle r = new javafx.scene.shape.Rectangle(60, 30, Color.GREEN); r.getTransforms().addAll(new Translate(60, 30), new Rotate(30), new Shear(.3, 0), new Scale(1.4, 1)); javafx.scene.shape.Rectangle s = new javafx.scene.shape.Rectangle(100, 20, 50, 50); s.setRotate(45); s.setOpacity(.5); return new Pane(r, s); }, p -> "ok");
    add("Css", () -> { Label l = new Label("styled by css"); l.setStyle("-fx-background-color: linear-gradient(to right, #f00, #00f); -fx-text-fill: white; -fx-padding: 10; -fx-background-radius: 12; -fx-font: bold italic 16px serif; -fx-effect: dropshadow(gaussian, black, 6, 0.3, 2, 2); -fx-border-color: green; -fx-border-width: 3; -fx-border-style: dashed;"); Button b = new Button("sheet"); b.getStyleClass().add("big"); Pane p = box(l, b); p.getStylesheets().add("data:text/css,.big%7B-fx-font-size:22px;-fx-base:gold;%7D .big:hover%7B-fx-base:tomato;%7D"); return p; }, p -> { Button b = (Button) ((VBox) p).getChildren().get(1); return b.getFont().getSize() + " hover=" + b.isHover(); }, "m:.15,.65");
    add("Fxml", () -> { try { FXMLLoader f = new FXMLLoader(); Node n = f.load(new ByteArrayInputStream(("<?xml version=\"1.0\"?><?import javafx.scene.layout.VBox?><?import javafx.scene.control.*?><VBox xmlns=\"http://javafx.com/javafx\" xmlns:fx=\"http://javafx.com/fxml\" fx:controller=\"Fx$Ctl\" spacing=\"5\"><TextField fx:id=\"field\" text=\"from fxml\"/><Button fx:id=\"go\" text=\"go\" onAction=\"#pressed\"/></VBox>").getBytes("UTF-8"))); return (VBox) n; } catch (Exception e) { log("" + e); return new VBox(); } }, p -> "ok", "c:.1,.3");
    add("ImageView", () -> { WritableImage w = new WritableImage(40, 40); for (int x = 0; x < 40; x++) for (int y = 0; y < 40; y++) w.getPixelWriter().setColor(x, y, Color.hsb(x * 9, 1, y / 40.0)); try { var o = new ByteArrayOutputStream(); ImageIO.write(toAwt(w), "png", o); javafx.scene.image.Image i = new javafx.scene.image.Image(new ByteArrayInputStream(o.toByteArray()), 90, 90, true, true); ImageView v = new ImageView(i); ImageView v2 = new ImageView(w); v2.setViewport(new Rectangle2D(10, 10, 20, 20)); v2.setFitWidth(80); v2.setFitHeight(80); return new HBox(4, v, v2); } catch (Exception e) { log("" + e); return new HBox(); } }, p -> "ok");
    add("Scene3D", () -> { Label l = new Label("3D=" + Platform.isSupported(ConditionalFeature.SCENE3D) + " " + new Box(1, 1, 1).getClass().getSimpleName()); return l; }, l -> l.getText());
    add("WebView", () -> { String s; try { Class.forName("javafx.scene.web.WebView"); s = "present"; } catch (Throwable t) { s = t.toString(); } return new Label(s); }, l -> l.getText());
    add("Media", () -> { String s; try { Class.forName("javafx.scene.media.MediaPlayer"); s = "present"; } catch (Throwable t) { s = t.toString(); } return new Label(s); }, l -> l.getText());
    add("Features", () -> new Label("x"), l -> { StringBuilder b = new StringBuilder(); for (ConditionalFeature f : ConditionalFeature.values()) b.append(f).append('=').append(Platform.isSupported(f)).append(' '); return b.toString(); });
    add("Transitions", () -> { javafx.scene.shape.Rectangle r = new javafx.scene.shape.Rectangle(30, 30, Color.RED); Pane p = new Pane(r); Label done = new Label("-"); done.setTranslateY(100); p.getChildren().add(done);
        TranslateTransition t = new TranslateTransition(Duration.millis(200)); t.setToX(100); FadeTransition f = new FadeTransition(Duration.millis(150)); f.setToValue(.5); RotateTransition ro = new RotateTransition(Duration.millis(150)); ro.setByAngle(90); ScaleTransition sc = new ScaleTransition(Duration.millis(150)); sc.setToX(1.5); sc.setToY(1.5); FillTransition fi = new FillTransition(Duration.millis(150)); fi.setFromValue(Color.RED); fi.setToValue(Color.BLUE); StrokeTransition st = new StrokeTransition(Duration.millis(150)); st.setFromValue(Color.BLACK); st.setToValue(Color.LIME); r.setStrokeWidth(3); PathTransition pa = new PathTransition(Duration.millis(200), new Line(15, 15, 150, 60)); PauseTransition pz = new PauseTransition(Duration.millis(100)); Timeline tl = new Timeline(new KeyFrame(Duration.millis(200), new KeyValue(r.arcWidthProperty(), 20, Interpolator.EASE_BOTH))); r.setArcHeight(20);
        SequentialTransition sq = new SequentialTransition(r, t, f, new ParallelTransition(r, ro, sc), fi, st, pz); pa.setNode(r); sq.getChildren().add(tl); long[] frames = new long[1]; new AnimationTimer() { public void handle(long n) { frames[0]++; } }.start(); sq.setOnFinished(e -> done.setText("done")); Platform.runLater(sq::play); return p; },
      p -> { javafx.scene.shape.Rectangle r = (javafx.scene.shape.Rectangle) p.getChildren().get(0); return ((Label) p.getChildren().get(1)).getText() + " x=" + r.getTranslateX() + " op=" + r.getOpacity() + " rot=" + r.getRotate() + " sc=" + r.getScaleX() + " fill=" + r.getFill() + " arc=" + r.getArcWidth(); }, "s:2000");
    add("Drag", () -> { Label a = new Label("DRAGME"), b = new Label("target"); a.setStyle("-fx-background-color: pink; -fx-padding: 8"); b.setStyle("-fx-background-color: lightblue; -fx-padding: 8"); b.setTranslateX(120); a.setOnDragDetected(e -> { Dragboard d = a.startDragAndDrop(TransferMode.MOVE); ClipboardContent c = new ClipboardContent(); c.putString("cargo"); d.setContent(c); e.consume(); log("start"); }); b.setOnDragOver(e -> { e.acceptTransferModes(TransferMode.MOVE); e.consume(); }); b.setOnDragDropped(e -> { log("dropped " + e.getDragboard().getString()); e.setDropCompleted(true); }); a.setOnDragDone(e -> log("done " + e.getTransferMode())); return new Pane(a, b); }, p -> "ok", "d:.1,.1>.6,.1", "s:500");
    add("Clipboard", () -> new Label("clip"), l -> { Clipboard c = Clipboard.getSystemClipboard(); ClipboardContent x = new ClipboardContent(); x.putString("fx \u00e9"); c.setContent(x); return c.getString() + " " + c.hasString(); });
  }
  public static class Ctl { @javafx.fxml.FXML TextField field; @javafx.fxml.FXML Button go; @javafx.fxml.FXML void pressed() { log("pressed " + field.getText() + " " + go.getText()); } }
  static java.awt.image.BufferedImage toAwt(javafx.scene.image.Image i) { var b = new java.awt.image.BufferedImage((int) i.getWidth(), (int) i.getHeight(), 2); for (int y = 0; y < b.getHeight(); y++) for (int x = 0; x < b.getWidth(); x++) b.setRGB(x, y, i.getPixelReader().getArgb(x, y)); return b; }
  static String b64(WritableImage i) throws IOException { var o = new ByteArrayOutputStream(); ImageIO.write(toAwt(i), "png", o); return Base64.getEncoder().encodeToString(o.toByteArray()); }

  static Stage stage; static Node cur; static String curName;
  static <T> T fx(Callable<T> c) throws Exception { FutureTask<T> t = new FutureTask<>(c); Platform.runLater(t); return t.get(30, TimeUnit.SECONDS); }
  static void open(String name) {
    for (Window w : new ArrayList<>(Window.getWindows())) w.hide(); stage = new Stage();
    Item it = ITEMS.get(name); curName = name; LOG.setLength(0); cur = it.make.get(); StackPane root = new StackPane(cur); StackPane.setAlignment(cur, Pos.TOP_LEFT); stage.setScene(new Scene(root, it.w, it.h)); stage.setTitle("Fx"); stage.setX(0); stage.setY(0); stage.sizeToScene(); stage.show(); stage.toFront(); stage.requestFocus();
  }
  static Point2D at(String spec) { String[] p = spec.split(","); Bounds b = stage.getScene().getRoot().localToScreen(stage.getScene().getRoot().getLayoutBounds()); return new Point2D(b.getMinX() + Double.parseDouble(p[0]) * b.getWidth(), b.getMinY() + Double.parseDouble(p[1]) * b.getHeight()); }
  static Robot robot;
  static void act(String spec) throws Exception {
    int i = spec.indexOf(':'); String kind = spec.substring(0, i), rest = spec.substring(i + 1);
    if (kind.equals("s")) { Thread.sleep(Integer.parseInt(rest)); return; }
    fx(() -> { if (robot == null) robot = new Robot(); return null; });
    if (kind.equals("t")) { for (char ch : rest.toCharArray()) fx(() -> { if (ch == ' ') robot.keyType(KeyCode.SPACE); else { boolean up = Character.isUpperCase(ch); if (up) robot.keyPress(KeyCode.SHIFT); robot.keyType(KeyCode.getKeyCode(String.valueOf(Character.toUpperCase(ch)))); if (up) robot.keyRelease(KeyCode.SHIFT); } return null; }); }
    else if (kind.equals("k")) { String[] p = rest.split(" "); KeyCode[] ks = new KeyCode[p.length]; for (int j = 0; j < p.length; j++) ks[j] = switch (p[j]) { case "ctrl" -> KeyCode.CONTROL; case "alt" -> KeyCode.ALT; case "shift" -> KeyCode.SHIFT; default -> KeyCode.valueOf(p[j]); }; fx(() -> { for (KeyCode k : ks) robot.keyPress(k); return null; }); Thread.sleep(30); fx(() -> { for (int j = ks.length - 1; j >= 0; j--) robot.keyRelease(ks[j]); return null; }); }
    else {
      String[] pts = rest.split(">"); Point2D a = fx(() -> { String[] q = pts[0].split(","); return at(q[0] + "," + q[1]); });
      fx(() -> { robot.mouseMove(a); return null; }); Thread.sleep(50);
      if (kind.equals("c") || kind.equals("dc") || kind.equals("rc")) { MouseButton b = kind.equals("rc") ? MouseButton.SECONDARY : MouseButton.PRIMARY; for (int n = 0; n < (kind.equals("dc") ? 2 : 1); n++) { fx(() -> { robot.mousePress(b); return null; }); Thread.sleep(20); fx(() -> { robot.mouseRelease(b); return null; }); Thread.sleep(30); } }
      else if (kind.equals("d")) { Point2D z = fx(() -> at(pts[1])); fx(() -> { robot.mousePress(MouseButton.PRIMARY); return null; }); for (int n = 1; n <= 8; n++) { int k = n; fx(() -> { robot.mouseMove(a.getX() + (z.getX() - a.getX()) * k / 8, a.getY() + (z.getY() - a.getY()) * k / 8); return null; }); Thread.sleep(40); } fx(() -> { robot.mouseRelease(MouseButton.PRIMARY); return null; }); }
      else if (kind.equals("w")) { int n = Integer.parseInt(rest.split(",")[2]); for (int k = 0; k < Math.abs(n); k++) { fx(() -> { robot.mouseWheel(Integer.signum(n)); return null; }); Thread.sleep(30); } }
    }
    Thread.sleep(400);
  }
  @Override public void start(Stage s) { stage = s; items(); Platform.setImplicitExit(false);
    Thread t = new Thread(() -> { try { commands(); } catch (Exception e) { e.printStackTrace(); } System.exit(0); }); t.setDaemon(true); t.start(); }
  static void commands() throws Exception {
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    System.out.println("READY " + String.join(",", ITEMS.keySet()));
    for (String line; (line = in.readLine()) != null; ) {
      String[] w = line.split(" ", 2); String arg = w.length > 1 ? w[1] : "";
      try {
        switch (w[0]) {
          case "open" -> { fx(() -> { open(arg); return null; }); Thread.sleep(400); System.out.println("OK " + String.join("\t", ITEMS.get(arg).acts)); }
          case "where" -> { String[] a = arg.split(" "); int[] p = fx(() -> { Point2D q = at(a[1]); return new int[] {(int) (q.getX() - stage.getX()), (int) (q.getY() - stage.getY())}; }); System.out.println("AT " + p[0] + " " + p[1]); }
          case "act" -> { act(arg.split(" ", 2)[1]); System.out.println("OK"); }
          case "state" -> { Thread.sleep(150); System.out.println("STATE " + fx(() -> ITEMS.get(curName).state.get()) + " LOG " + LOG); }
          case "sheet" -> { for (var e : ITEMS.entrySet()) { try { fx(() -> { open(e.getKey()); return null; }); Thread.sleep(e.getKey().equals("Transitions") ? 2500 : 700); System.out.println("CELL " + e.getKey() + " " + fx(() -> b64(stage.getScene().snapshot(null)))); } catch (Exception x) { System.out.println("CELL " + e.getKey() + " FAIL " + x); } } System.out.println("OK"); }
          case "quit" -> System.exit(0);
          default -> System.out.println("ERR");
        }
      } catch (Throwable t) { System.out.println("ERR " + t + " " + t.getCause()); t.printStackTrace(); }
    }
  }
  public static void main(String[] a) { launch(a); }
}
