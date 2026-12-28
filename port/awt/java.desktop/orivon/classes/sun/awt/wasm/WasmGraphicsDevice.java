/*
 * browser-jvm: AWT for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */
package sun.awt.wasm;

import java.awt.DisplayMode;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.Rectangle;

final class WasmGraphicsDevice extends GraphicsDevice {
    private final WasmGraphicsConfig config = new WasmGraphicsConfig(this);
    private volatile Rectangle bounds;
    private final double scale = WasmDisplay.scale();

    WasmGraphicsDevice() {
        int size = WasmDisplay.screenSize();
        setSize(size >>> 16, size & 0xffff);
    }

    void setSize(int width, int height) {
        bounds = new Rectangle(0, 0, width, height);
    }

    double getScale() {
        return scale;
    }

    Rectangle getBounds() {
        return new Rectangle(bounds);
    }

    @Override
    public int getType() {
        return TYPE_RASTER_SCREEN;
    }

    @Override
    public String getIDstring() {
        return "page";
    }

    /** In the message of the exception that says there is no java.awt.Robot. */
    @Override
    public String toString() {
        return "a web page";
    }

    @Override
    public GraphicsConfiguration[] getConfigurations() {
        return new GraphicsConfiguration[] {config};
    }

    @Override
    public GraphicsConfiguration getDefaultConfiguration() {
        return config;
    }

    @Override
    public DisplayMode getDisplayMode() {
        Rectangle b = bounds;
        return new DisplayMode(b.width, b.height, 32, DisplayMode.REFRESH_RATE_UNKNOWN);
    }

    @Override
    public boolean isWindowTranslucencySupported(WindowTranslucency kind) {
        return true;
    }
}
