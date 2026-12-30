import org.apache.tika.Tika;
public class Main {
    public static void main(String[] a) throws Exception {
        var t = new Tika();
        String[][] docs = {{"a.html", "<html><head><title>T</title></head><body><p>Hello <b>world</b></p></body></html>"}, {"a.xml", "<?xml version=\"1.0\"?><r><x>text</x></r>"}, {"a.txt", "plain text here"}, {"a.rtf", "{\\rtf1 rich text}"}, {"a.csv", "a,b,c\n1,2,3\n"}};
        for (var d : docs) {
            var bytes = d[1].getBytes();
            System.out.println(d[0] + " " + t.detect(bytes, d[0]) + " | " + t.parseToString(new java.io.ByteArrayInputStream(bytes)).trim().replaceAll("\\s+", " "));
        }
        var z = new java.io.ByteArrayOutputStream();
        try (var zo = new java.util.zip.ZipOutputStream(z)) { zo.putNextEntry(new java.util.zip.ZipEntry("in.txt")); zo.write("inside a zip".getBytes()); }
        System.out.println(t.parseToString(new java.io.ByteArrayInputStream(z.toByteArray())).trim().replaceAll("\\s+", " "));
    }
}
