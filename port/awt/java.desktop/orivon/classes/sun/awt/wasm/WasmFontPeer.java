/*
 * browser-jvm: AWT for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */
package sun.awt.wasm;

import sun.awt.PlatformFont;

/** Which characters a logical font has: printing to PostScript asks before it names a font there. */
final class WasmFontPeer extends PlatformFont {

    WasmFontPeer(String name, int style) {
        super(name, style);
    }

    @Override
    protected char getMissingGlyphCharacter() {
        return '\u274f';
    }
}
