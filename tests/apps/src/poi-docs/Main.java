import org.apache.poi.xwpf.usermodel.*;
import org.apache.poi.xslf.usermodel.*;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
public class Main {
    public static void main(String[] a) throws Exception {
        try (var d = new XWPFDocument()) {
            for (int i = 0; i < 100; i++) d.createParagraph().createRun().setText("paragraph " + i);
            var t = d.createTable(3, 3); t.getRow(1).getCell(1).setText("mid");
            try (var o = new java.io.FileOutputStream("d.docx")) { d.write(o); }
        }
        try (var d = new XWPFDocument(new java.io.FileInputStream("d.docx")); var e = new XWPFWordExtractor(d)) { var s = e.getText(); System.out.println(s.length() + " " + s.hashCode()); }
        try (var p = new XMLSlideShow()) {
            for (int i = 0; i < 10; i++) { var sh = p.createSlide().createTextBox(); sh.setText("slide " + i); sh.setAnchor(new java.awt.Rectangle(10, 10, 100, 50)); }
            try (var o = new java.io.FileOutputStream("p.pptx")) { p.write(o); }
        }
        try (var p = new XMLSlideShow(new java.io.FileInputStream("p.pptx"))) { System.out.println(p.getSlides().size() + " " + ((XSLFTextShape) p.getSlides().get(9).getShapes().get(0)).getText()); }
    }
}
