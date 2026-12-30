import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
public class Main {
    public static void main(String[] a) throws Exception {
        var img = new BufferedImage(1200, 800, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 800; y++) for (int x = 0; x < 1200; x++) img.setRGB(x, y, (x * 255 / 1200) << 16 | (y * 255 / 800) << 8 | ((x ^ y) & 255));
        ImageIO.write(img, "jpg", new java.io.File("a.jpg"));
        var small = net.coobird.thumbnailator.Thumbnails.of("a.jpg").scale(0.25).asBufferedImage();
        System.out.println(small.getWidth() + "x" + small.getHeight());
        var s2 = org.imgscalr.Scalr.resize(img, org.imgscalr.Scalr.Method.ULTRA_QUALITY, 300);
        System.out.println(s2.getWidth() + "x" + s2.getHeight() + " " + Integer.toHexString(s2.getRGB(150, 100) >>> 6));
        var rot = net.coobird.thumbnailator.Thumbnails.of(img).size(600, 400).rotate(90).asBufferedImage();
        System.out.println(rot.getWidth() + "x" + rot.getHeight());
        var md = com.drew.imaging.ImageMetadataReader.readMetadata(new java.io.File("a.jpg"));
        for (var dir : md.getDirectories()) if (dir.getName().equals("JPEG")) for (var t : dir.getTags()) if (t.getTagName().startsWith("Image")) System.out.println(t.getTagName() + " = " + t.getDescription());
        for (String f : new String[] {"png", "gif", "bmp", "tiff", "wbmp"}) { var o = new java.io.ByteArrayOutputStream(); System.out.println(f + " " + ImageIO.write(f.equals("wbmp") ? new BufferedImage(10, 10, BufferedImage.TYPE_BYTE_BINARY) : s2, f, o)); }
    }
}
