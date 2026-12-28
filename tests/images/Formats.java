// The picture formats of javax.imageio: what is written, byte for byte, and what is read back.
import java.awt.*;
import java.awt.color.*;
import java.awt.image.*;
import java.io.*;
import java.util.*;
import java.util.zip.CRC32;
import javax.imageio.*;
import javax.imageio.stream.ImageOutputStream;

public class Formats {
    static String sum(byte[] bytes) {
        CRC32 crc = new CRC32();
        crc.update(bytes);
        return "%d bytes %08x".formatted(bytes.length, crc.getValue());
    }

    static BufferedImage picture(int type) {
        BufferedImage image = new BufferedImage(120, 80, type);
        for (int y = 0; y < 80; y++) for (int x = 0; x < 120; x++) image.setRGB(x, y, 0xff000000 | x * 2 << 16 | y * 3 << 8 | (x * y >> 3 & 255));
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillOval(30, 20, 50, 40);
        g.dispose();
        return image;
    }

    static byte[] write(BufferedImage image, String format, Boolean progressive, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName(format).next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        if (progressive != null) {
            if (progressive) param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            if (quality >= 0) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(quality);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream to = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(to);
            writer.write(null, new IIOImage(image, null, null), param);
        }
        writer.dispose();
        return out.toByteArray();
    }

    static void there(String name, byte[] bytes) throws IOException {
        System.out.println(name + ": " + sum(bytes));
        BufferedImage back = ImageIO.read(new ByteArrayInputStream(bytes));
        System.out.println("  read " + back.getWidth() + "x" + back.getHeight() + " " + Draw.sum(back));
    }

    static void refused(String name, byte[] bytes) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            System.out.println(name + ": " + (image == null ? "no picture" : Draw.sum(image)));
        } catch (Exception e) {
            System.out.println(name + ": " + e);
        }
    }

    public static void main(String[] args) throws Exception {
        Set<String> names = new TreeSet<>();
        for (String n : ImageIO.getWriterFormatNames()) names.add(n.toLowerCase(Locale.ROOT));
        System.out.println(names);
        BufferedImage rgb = picture(BufferedImage.TYPE_INT_RGB), argb = picture(BufferedImage.TYPE_INT_ARGB);
        there("png", write(rgb, "png", null, 0));
        there("png with alpha", write(argb, "png", null, 0));
        there("png interlaced", write(argb, "png", true, -1));
        there("jpeg", write(rgb, "jpeg", null, 0));
        there("jpeg progressive", write(rgb, "jpeg", true, 0.9f));
        there("jpeg small", write(rgb, "jpeg", false, 0.2f));
        there("jpeg grey", write(picture(BufferedImage.TYPE_BYTE_GRAY), "jpeg", null, 0));
        there("gif", write(picture(BufferedImage.TYPE_BYTE_INDEXED), "gif", null, 0));
        there("bmp", write(rgb, "bmp", null, 0));
        there("wbmp", write(picture(BufferedImage.TYPE_BYTE_BINARY), "wbmp", null, 0));
        there("tiff", write(rgb, "tiff", null, 0));
        byte[] jpeg = write(rgb, "jpeg", null, 0), png = write(rgb, "png", null, 0);
        byte[] bad = jpeg.clone();
        bad[3] = 0;
        refused("a broken jpeg", bad);
        refused("half a jpeg", Arrays.copyOf(jpeg, 300));
        refused("half a png", Arrays.copyOf(png, png.length / 2));
        refused("no picture", new byte[100]);
        // Toolkit's own decoders, which are not imageio's.
        for (byte[] bytes : new byte[][] {jpeg, png, write(picture(BufferedImage.TYPE_BYTE_INDEXED), "gif", null, 0)}) {
            Image image = Toolkit.getDefaultToolkit().createImage(bytes);
            MediaTracker tracker = new MediaTracker(new Container());
            tracker.addImage(image, 0);
            tracker.waitForAll();
            BufferedImage copy = new BufferedImage(120, 80, BufferedImage.TYPE_INT_ARGB);
            copy.createGraphics().drawImage(image, 0, 0, null);
            System.out.println("toolkit " + tracker.isErrorAny() + " " + Draw.sum(copy));
        }
        // Colour spaces go through lcms.
        for (int cs : new int[] {ColorSpace.CS_GRAY, ColorSpace.CS_LINEAR_RGB, ColorSpace.CS_CIEXYZ, ColorSpace.CS_PYCC}) {
            float[] c = ColorSpace.getInstance(cs).fromRGB(new float[] {0.8f, 0.3f, 0.1f});
            float[] b = ColorSpace.getInstance(cs).toRGB(c);
            System.out.println("colour space " + cs + " " + rounded(c) + " and back " + rounded(b));
        }
        System.out.println("to grey " + Draw.sum(new ColorConvertOp(ColorSpace.getInstance(ColorSpace.CS_GRAY), null).filter(rgb, null)));
        System.out.println("to linear " + Draw.sum(new ColorConvertOp(ColorSpace.getInstance(ColorSpace.CS_LINEAR_RGB), null).filter(rgb, null)));
        ICC_Profile profile = ICC_Profile.getInstance(ColorSpace.CS_sRGB);
        System.out.println(profile.getNumComponents() + " " + profile.getMajorVersion() + " " + sum(profile.getData()));
    }

    static String rounded(float[] values) {
        StringBuilder s = new StringBuilder();
        for (float v : values) s.append(" %.4f".formatted(v));
        return s.substring(1);
    }
}
