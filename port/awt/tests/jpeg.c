/* Decodes each file with libjpeg; a broken one leaves through longjmp. */
#include <setjmp.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include "jpeglib.h"
#include "hash.h"

struct err {
    struct jpeg_error_mgr pub;
    jmp_buf back;
    char message[JMSG_LENGTH_MAX];
    int warnings;
};

static void fail(j_common_ptr cinfo) {
    struct err *e = (struct err *) cinfo->err;
    cinfo->err->format_message(cinfo, e->message);
    longjmp(e->back, 1);
}

/* HotSpot's, which the library's messages are formatted with. */
int jio_snprintf(char *str, size_t count, const char *fmt, ...) {
    va_list args;
    va_start(args, fmt);
    int n = vsnprintf(str, count, fmt, args);
    va_end(args);
    return n;
}

/* The JDK's libjpeg has no reader of files (Java gives it its bytes): this one gives it a file held in memory, and an end
 * marker when the file stops early, as libjpeg's own readers do. */
static const JOCTET END[2] = {0xff, JPEG_EOI};

static void nothing(j_decompress_ptr c) {
}

static boolean fill(j_decompress_ptr c) {
    c->src->next_input_byte = END;
    c->src->bytes_in_buffer = 2;
    return TRUE;
}

static void skip(j_decompress_ptr c, long n) {
    if (n <= 0) return;
    if ((size_t) n > c->src->bytes_in_buffer) {
        fill(c);
        return;
    }
    c->src->next_input_byte += n;
    c->src->bytes_in_buffer -= n;
}

static void say(j_common_ptr cinfo) {
    struct err *e = (struct err *) cinfo->err;
    e->warnings++;
}

int main(int argc, char **argv) {
    for (int i = 1; i < argc; i++) {
        struct jpeg_decompress_struct c;
        struct err e = {0};
        unsigned char *row = NULL;
        FILE *f = fopen(argv[i], "rb");
        static unsigned char file[1 << 16];
        const char *name = argv[i];
        for (const char *p = argv[i]; *p; p++) if (*p == '/') name = p + 1;
        if (!f) { printf("%s: cannot open\n", name); return 1; }
        c.err = jpeg_std_error(&e.pub);
        e.pub.error_exit = fail;
        e.pub.output_message = say;
        if (setjmp(e.back)) {
            printf("%s: refused: %s\n", name, e.message);
            jpeg_destroy_decompress(&c);
            free(row);
            fclose(f);
            continue;
        }
        jpeg_create_decompress(&c);
        struct jpeg_source_mgr source = {file, fread(file, 1, sizeof file, f), nothing, fill, skip,
                                         jpeg_resync_to_restart, nothing};
        c.src = &source;
        jpeg_read_header(&c, TRUE);
        jpeg_start_decompress(&c);
        row = malloc((size_t) c.output_width * c.output_components);
        uint64_t h = FNV_START;
        while (c.output_scanline < c.output_height) {
            jpeg_read_scanlines(&c, &row, 1);
            h = fnv(h, row, (size_t) c.output_width * c.output_components);
        }
        jpeg_finish_decompress(&c);
        printf("%s: %ux%ux%d %016llx warnings %d\n", name, c.output_width, c.output_height, c.output_components,
               (unsigned long long) h, e.warnings);
        jpeg_destroy_decompress(&c);
        free(row);
        fclose(f);
    }
    return 0;
}
