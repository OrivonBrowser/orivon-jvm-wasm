import javax.swing.*;
import java.awt.*;
import org.fife.ui.rsyntaxtextarea.*;
import org.fife.ui.rtextarea.RTextScrollPane;
public class Rsta {
  public static void main(String[] a) { SwingUtilities.invokeLater(() -> {
    JFrame f = new JFrame("Editor"); RSyntaxTextArea t = new RSyntaxTextArea(20, 60); t.setSyntaxEditingStyle(SyntaxConstants.SYNTAX_STYLE_JAVA); t.setCodeFoldingEnabled(true);
    t.setText("public class Hello {\n    public static void main(String[] args) {\n        System.out.println(\"hi\"); // comment\n    }\n}\n"); t.setCaretPosition(0); f.add(new RTextScrollPane(t)); f.pack(); f.setVisible(true); }); }
}
