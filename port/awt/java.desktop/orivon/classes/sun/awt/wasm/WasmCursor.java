/*
 * browser-jvm: AWT for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */
package sun.awt.wasm;

import java.awt.Dimension;
import java.awt.Image;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

import javax.imageio.ImageIO;

import sun.awt.CustomCursor;

/** A cursor of the program's own, as the page's style sheet takes it: a picture in an address. */
final class WasmCursor extends CustomCursor {
    private static final long serialVersionUID = 1;
    /** Browsers show none that is larger. */
    static final int LARGEST = 128;

    private transient String address;
    private transient int hotX, hotY;

    WasmCursor(Image picture, Point hotSpot, String name) {
        super(picture, hotSpot, name);
    }

    static Dimension bestSize(int width, int height) {
        if (width <= 0 || height <= 0) return new Dimension(0, 0);
        double by = Math.min(1, (double) LARGEST / Math.max(width, height));
        return new Dimension(Math.max(1, (int) (width * by)), Math.max(1, (int) (height * by)));
    }

    @Override
    protected void createNativeCursor(Image picture, int[] pixels, int width, int height, int x, int y) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", png);
        } catch (IOException e) {
            return; // the page then shows its own
        }
        address = "data:image/png;base64," + Base64.getEncoder().encodeToString(png.toByteArray());
        hotX = x;
        hotY = y;
    }

    /** False if there is no picture to show. */
    boolean show() {
        if (address == null) return false;
        WasmDisplay.send(WasmDisplay.CURSOR, 0, WasmDisplay.CURSOR_PICTURE, hotX, hotY, 0, address);
        return true;
    }
}
