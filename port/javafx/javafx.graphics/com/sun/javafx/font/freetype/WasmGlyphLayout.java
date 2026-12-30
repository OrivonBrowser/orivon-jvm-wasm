/*
 * browser-jvm: JavaFX for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */
package com.sun.javafx.font.freetype;

import com.sun.javafx.font.CharToGlyphMapper;
import com.sun.javafx.font.CompositeFontResource;
import com.sun.javafx.font.FontResource;
import com.sun.javafx.font.FontStrike;
import com.sun.javafx.font.PGFont;
import com.sun.javafx.text.GlyphLayout;
import com.sun.javafx.text.GlyphLayoutManager;
import com.sun.javafx.text.TextRun;

/**
 * Places the glyphs of what JavaFX calls complex text: letters that change
 * their form next to others, marks, ligatures, text from right to left.
 * HarfBuzz shapes it, a part for each font that has its characters.
 */
final class WasmGlyphLayout extends GlyphLayout {
    /** Of a shaped glyph: which, the place of its first character, its width in 1/65536 of the size. */
    private static final int NUMBERS = 3;

    /** Called by the font, which keeps other threads away from its face meanwhile. Null if it cannot. */
    static native int[] shape(long face, char[] text, int start, int length, boolean rightToLeft);

    @Override
    public void layout(TextRun run, PGFont font, FontStrike strike, char[] text) {
        FontResource resource = font.getFontResource();
        CharToGlyphMapper mapper = resource.getGlyphMapper();
        int start = run.getStart(), length = run.getLength();
        boolean rightToLeft = (run.getLevel() & 1) != 0;

        // Where the font changes: parts[i] to parts[i + 1] is of slot slots[i].
        int[] parts = new int[length + 1], slots = new int[length];
        int found = 0;
        for (int i = 0; i < length; ) {
            int c = Character.codePointAt(text, start + i, start + length);
            int slot = mapper.charToGlyph(c) >>> 24;
            // A mark, a joiner or a space stays with the letters before it, if their font has it or needs none.
            if (found > 0 && slot != slots[found - 1] && follows(c, resource, slots[found - 1])) slot = slots[found - 1];
            if (found == 0 || slot != slots[found - 1]) {
                parts[found] = i;
                slots[found++] = slot;
            }
            i += Character.charCount(c);
        }
        parts[found] = length;

        int[][] shaped = new int[found][];
        int count = 0;
        for (int i = 0; i < found; i++) {
            int from = start + parts[i], n = parts[i + 1] - parts[i];
            FontResource part = resource instanceof CompositeFontResource c ? c.getSlotResource(slots[i]) : resource;
            if (part instanceof FTFontFile file) shaped[i] = file.shape(text, from, n, rightToLeft);
            if (shaped[i] == null) shaped[i] = unshaped(part, text, from, n, rightToLeft);
            count += shaped[i].length / NUMBERS;
        }

        int[] glyphs = new int[count], indices = new int[count];
        float[] positions = new float[2 * count + 2];
        int at = 0;
        long x = 0;
        for (int k = 0; k < found; k++) {
            int i = rightToLeft ? found - 1 - k : k;
            for (int g = 0; g < shaped[i].length; g += NUMBERS) {
                glyphs[at] = slots[i] << 24 | shaped[i][g];
                indices[at] = parts[i] + shaped[i][g + 1];
                // Each to 1/1024 of a pixel, as Pango has them: sums of many are then desktop Java's.
                x += Math.round(shaped[i][g + 2] * (double) font.getSize() * 1024 / 65536);
                positions[2 * ++at] = (float) x / 1024;
            }
        }
        run.shape(count, glyphs, positions, indices);
    }

    private static boolean follows(int c, FontResource resource, int slot) {
        if (Character.isIdentifierIgnorable(c)) return true;
        int type = Character.getType(c);
        if (type != Character.NON_SPACING_MARK && type != Character.ENCLOSING_MARK && type != Character.COMBINING_SPACING_MARK
            && !Character.isSpaceChar(c)) return false;
        CharToGlyphMapper mapper = ((CompositeFontResource) resource).getSlotResource(slot).getGlyphMapper();
        return mapper.charToGlyph(c) != mapper.getMissingGlyphCode();
    }

    /** A glyph a character, for a font with nothing to shape by. */
    private static int[] unshaped(FontResource font, char[] text, int start, int length, boolean rightToLeft) {
        int[] result = new int[NUMBERS * length];
        int at = 0;
        for (int i = rightToLeft ? length : 0; rightToLeft ? i > 0 : i < length; ) {
            int c = rightToLeft ? Character.codePointBefore(text, start + i, start) : Character.codePointAt(text, start + i, start + length);
            if (rightToLeft) i -= Character.charCount(c);
            int glyph = font.getGlyphMapper().charToGlyph(c);
            result[at++] = glyph;
            result[at++] = i;
            result[at++] = Math.round(font.getAdvance(glyph, 1) * 65536);
            if (!rightToLeft) i += Character.charCount(c);
        }
        return java.util.Arrays.copyOf(result, at);
    }

    @Override
    public void dispose() {
        GlyphLayoutManager.dispose(this);
    }
}
