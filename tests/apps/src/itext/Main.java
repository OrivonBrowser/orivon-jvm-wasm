import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
public class Main {
    public static void main(String[] a) throws Exception {
        var out = new java.io.ByteArrayOutputStream();
        var d = new Document(); PdfWriter.getInstance(d, out); d.open();
        var t = new PdfPTable(4);
        for (int i = 0; i < 1600; i++) t.addCell("cell " + i);
        d.add(new Paragraph("Title \u00e9")); d.add(t); d.close();
        var r = new PdfReader(out.toByteArray());
        var ex = new PdfTextExtractor(r);
        String first = ex.getTextFromPage(1);
        System.out.println(r.getNumberOfPages() + " " + first.length() + " " + first.substring(0, 30).replace('\n', ' '));
    }
}
