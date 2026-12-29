import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.Loader;
public class Main {
    public static void main(String[] a) throws Exception {
        try (var d = new PDDocument()) {
            var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (int p = 0; p < 20; p++) {
                var page = new PDPage(); d.addPage(page);
                try (var c = new PDPageContentStream(d, page)) {
                    c.beginText(); c.setFont(font, 11); c.newLineAtOffset(50, 750);
                    for (int i = 0; i < 40; i++) { c.showText("page " + p + " line " + i + " the quick brown fox"); c.newLineAtOffset(0, -15); }
                    c.endText(); c.addRect(40, 40, 100, 50); c.fill();
                }
            }
            d.save("x.pdf");
        }
        try (var d = Loader.loadPDF(new java.io.File("x.pdf"))) {
            var s = new PDFTextStripper().getText(d);
            System.out.println(d.getNumberOfPages() + " " + s.length() + " " + s.hashCode());
            var img = new PDFRenderer(d).renderImageWithDPI(3, 72);
            int dark = 0; for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) if ((img.getRGB(x, y) & 0xff) < 128) dark++;
            System.out.println(img.getWidth() + "x" + img.getHeight() + " " + (dark > 4000) + " " + (dark < 100000));
        }
    }
}
