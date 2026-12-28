/* Decodes each file with libpng into RGBA; a broken one leaves through longjmp. */
#include <setjmp.h>
#include <stdio.h>
#include <stdlib.h>
#include "png.h"
#include "hash.h"

static char message[256];

static void fail(png_structp png, png_const_charp what) {
    snprintf(message, sizeof message, "%s", what);
    png_longjmp(png, 1);
}

static void warn(png_structp png, png_const_charp what) {
}

int main(int argc, char **argv) {
    for (int i = 1; i < argc; i++) {
        const char *name = argv[i];
        for (const char *p = argv[i]; *p; p++) if (*p == '/') name = p + 1;
        FILE *f = fopen(argv[i], "rb");
        if (!f) { printf("%s: cannot open\n", name); return 1; }
        png_structp png = png_create_read_struct(PNG_LIBPNG_VER_STRING, NULL, fail, warn);
        png_infop info = png_create_info_struct(png);
        unsigned char *volatile pixels = NULL;
        png_bytep *volatile rows = NULL;
        if (setjmp(png_jmpbuf(png))) {
            printf("%s: refused: %s\n", name, message);
        } else {
            png_init_io(png, f);
            png_read_info(png, info);
            png_uint_32 w = png_get_image_width(png, info), h = png_get_image_height(png, info);
            png_set_expand(png);
            png_set_gray_to_rgb(png);
            png_set_add_alpha(png, 0xff, PNG_FILLER_AFTER);
            png_set_interlace_handling(png);
            png_read_update_info(png, info);
            size_t stride = png_get_rowbytes(png, info);
            pixels = malloc(stride * h);
            rows = malloc(h * sizeof *rows);
            for (png_uint_32 y = 0; y < h; y++) rows[y] = pixels + y * stride;
            png_read_image(png, rows);
            png_read_end(png, NULL);
            printf("%s: %ux%u %016llx\n", name, (unsigned) w, (unsigned) h,
                   (unsigned long long) fnv(FNV_START, pixels, stride * h));
        }
        png_destroy_read_struct(&png, &info, NULL);
        free(pixels);
        free(rows);
        fclose(f);
    }
    return 0;
}
