/* Draws letters of a font file with FreeType: a picture of one, and a number for all of them. */
#include <stdio.h>
#include <ft2build.h>
#include FT_FREETYPE_H
#include "hash.h"

int main(int argc, char **argv) {
    FT_Library library;
    FT_Face face;
    int major, minor, patch;
    if (FT_Init_FreeType(&library)) return 1;
    FT_Library_Version(library, &major, &minor, &patch);
    printf("FreeType %d.%d.%d\n", major, minor, patch);
    printf("a file that is not there: %d\n", FT_New_Face(library, "no-such-font.ttf", 0, &face));
    if (FT_New_Face(library, argv[1], 0, &face)) return 1;
    printf("%s %s, %ld glyphs\n", face->family_name, face->style_name, face->num_glyphs);
    FT_Set_Char_Size(face, 0, 14 * 64, 72, 72);
    FT_Load_Char(face, 'g', FT_LOAD_RENDER);
    FT_Bitmap *b = &face->glyph->bitmap;
    for (unsigned y = 0; y < b->rows; y++) {
        for (unsigned x = 0; x < b->width; x++) putchar(" .:-=+*#%@"[b->buffer[y * b->pitch + x] * 9 / 255]);
        putchar('\n');
    }
    static const int sizes[] = {9, 17, 48, 133};
    static const int loads[] = {FT_LOAD_RENDER, FT_LOAD_RENDER | FT_LOAD_NO_HINTING,
                                FT_LOAD_RENDER | FT_LOAD_TARGET_MONO};
    for (int s = 0; s < 4; s++) {
        for (int l = 0; l < 3; l++) {
            uint64_t h = FNV_START;
            FT_Set_Char_Size(face, 0, sizes[s] * 64, 96, 96);
            for (int c = 32; c < 0x250; c++) {
                if (FT_Load_Char(face, c, loads[l])) continue;
                FT_Bitmap *m = &face->glyph->bitmap;
                h = fnv(h, &face->glyph->advance.x, sizeof(long) > 4 ? 4 : sizeof(long));
                for (unsigned y = 0; y < m->rows; y++) {
                    h = fnv(h, m->buffer + y * m->pitch, m->pixel_mode == FT_PIXEL_MODE_MONO ? (m->width + 7) / 8 : m->width);
                }
            }
            printf("size %d, way %d: %016llx\n", sizes[s], l, (unsigned long long) h);
        }
    }
    FT_Done_Face(face);
    FT_Done_FreeType(library);
    return 0;
}
