import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.QRCodeWriter;
public class Main {
    public static void main(String[] a) throws Exception {
        for (var f : new BarcodeFormat[] {BarcodeFormat.QR_CODE, BarcodeFormat.CODE_128, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC, BarcodeFormat.PDF_417}) {
            int ok = 0;
            for (int i = 0; i < 10; i++) {
                String text = "ORIVON-" + i * 1234567;
                BitMatrix m = new MultiFormatWriter().encode(text, f, 300, 300);
                int w = m.getWidth(), h = m.getHeight(), q = 20;
                int[] px = new int[(w + 2 * q) * (h + 2 * q)]; java.util.Arrays.fill(px, -1);
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (m.get(x, y)) px[(y + q) * (w + 2 * q) + x + q] = 0xff000000;
                int s = f == BarcodeFormat.DATA_MATRIX || f == BarcodeFormat.PDF_417 ? 4 : 1;
                int W = (w + 2 * q) * s, H = (h + 2 * q) * s; int[] big = new int[W * H];
                for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) big[y * W + x] = px[(y / s) * (w + 2 * q) + x / s];
                try { var r = new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(W, H, big))), java.util.Map.of(DecodeHintType.TRY_HARDER, true)); if (r.getText().equals(text)) ok++; }
                catch (NotFoundException e) { }
            }
            System.out.println(f + " " + ok);
        }
    }
}
