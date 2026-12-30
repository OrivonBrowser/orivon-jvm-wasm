import java.awt.*;
public class Panel3 {
  public static void main(String[] a) throws Exception {
    Frame f = new Frame("P3"); f.setLayout(null); f.setSize(520, 460);
    for (String s : a[0].split(",")) {
      Component c = switch (s) {
        case "panel" -> { Panel p = new Panel(); p.setBackground(new Color(200, 220, 200)); p.add(new Button("in panel")); p.setBounds(10, 330, 200, 60); yield p; }
        case "label" -> { Label l = new Label("x"); l.setBounds(230, 340, 100, 24); yield l; }
        case "canvas" -> { Canvas l = new Canvas(); l.setBounds(370, 220, 100, 80); yield l; }
        case "scroll" -> { ScrollPane sp = new ScrollPane(); sp.add(new Canvas()); sp.setBounds(220, 220, 130, 100); yield sp; }
        case "text" -> { TextArea t = new TextArea(); t.setBounds(10, 190, 200, 100); yield t; }
        case "bar" -> { Scrollbar t = new Scrollbar(0); t.setBounds(220, 190, 180, 18); yield t; }
        case "choice" -> { Choice t = new Choice(); t.setBounds(10, 90, 120, 26); yield t; }
        default -> null;
      };
      f.add(c);
    }
    f.setVisible(true); Thread.sleep(2000); System.out.println("READY");
    System.in.read(); 
  }
}
