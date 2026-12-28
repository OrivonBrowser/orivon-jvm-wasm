import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.Iterator;
import javax.imageio.*;
import javax.imageio.stream.ImageOutputStream;

/** Writes the pictures the C programs decode: a JPEG (baseline and progressive), a PNG (with and without
 *  interlace), and broken copies of each, which the decoders refuse through longjmp. */
public class Pictures {
    public static void main(String[] args) throws IOException {
        Path to = Path.of(args[0]);
        var rgb = new BufferedImage(97, 61, BufferedImage.TYPE_INT_RGB);
        var argb = new BufferedImage(97, 61, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 61; y++) for (int x = 0; x < 97; x++) {
            int c = (x * 255 / 96) << 16 | (y * 255 / 60) << 8 | ((x ^ y) & 255);
            rgb.setRGB(x, y, c);
            argb.setRGB(x, y, ((x + y) * 3 & 255) << 24 | c);
        }
        write(rgb, "jpeg", false, to.resolve("plain.jpg"));
        write(rgb, "jpeg", true, to.resolve("progressive.jpg"));
        write(argb, "png", false, to.resolve("plain.png"));
        write(argb, "png", true, to.resolve("interlaced.png"));
        byte[] jpg = Files.readAllBytes(to.resolve("plain.jpg"));
        byte[] notJpeg = jpg.clone();
        notJpeg[0] = 'x';
        Files.write(to.resolve("broken-start.jpg"), notJpeg);
        Files.write(to.resolve("cut.jpg"), java.util.Arrays.copyOf(jpg, jpg.length / 2));
        byte[] png = Files.readAllBytes(to.resolve("plain.png"));
        byte[] badCrc = png.clone();
        badCrc[29] ^= 1; // the checksum of IHDR
        Files.write(to.resolve("broken-crc.png"), badCrc);
        Files.write(to.resolve("cut.png"), java.util.Arrays.copyOf(png, png.length / 2));
    }

    static void write(BufferedImage image, String format, boolean progressive, Path file) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName(format);
        ImageWriter writer = writers.next();
        var param = writer.getDefaultWriteParam();
        if (progressive) param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
        try (ImageOutputStream out = ImageIO.createImageOutputStream(file.toFile())) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        }
    }
}
