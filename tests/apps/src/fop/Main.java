import org.apache.fop.apps.*;
import javax.xml.transform.*;
import javax.xml.transform.sax.SAXResult;
import javax.xml.transform.stream.StreamSource;
public class Main {
    public static void main(String[] a) throws Exception {
        var f = FopFactory.newInstance(new java.io.File(".").toURI());
        for (String mime : new String[] {MimeConstants.MIME_PDF, MimeConstants.MIME_PLAIN_TEXT}) {
            var out = new java.io.ByteArrayOutputStream();
            var db = javax.xml.parsers.DocumentBuilderFactory.newInstance(); db.setNamespaceAware(true);
            var doc = db.newDocumentBuilder().parse(new java.io.File("in.fo"));
            var fop = f.newFop(mime, out);
            TransformerFactory.newInstance().newTransformer().transform(new javax.xml.transform.dom.DOMSource(doc), new SAXResult(fop.getDefaultHandler()));
            System.out.println(fop.getResults().getPageCount() + " " + (out.size() > 10000));
        }
    }
}
