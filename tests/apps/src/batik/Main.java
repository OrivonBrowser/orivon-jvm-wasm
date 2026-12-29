import org.apache.batik.transcoder.image.PNGTranscoder;
import org.apache.batik.transcoder.*;
public class Main {
    public static void main(String[] a) throws Exception {
        var t = new PNGTranscoder();
        var out = new java.io.ByteArrayOutputStream();
        t.transcode(new TranscoderInput(new java.io.File("a.svg").toURI().toString()), new TranscoderOutput(out));
        var img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(out.toByteArray()));
        System.out.println(img.getWidth() + "x" + img.getHeight() + " " + Integer.toHexString(img.getRGB(1, 1) >>> 20) + " " + Integer.toHexString(img.getRGB(398, 298) >>> 4 & 0xf));
    }
}
