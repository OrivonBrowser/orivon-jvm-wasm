/* FNV-1a over what a decoder or a renderer produced: two systems that print the same number made the same bytes. */
#include <stddef.h>
#include <stdint.h>

static uint64_t fnv(uint64_t h, const void *bytes, size_t n) {
    const unsigned char *p = bytes;
    while (n--) h = (h ^ *p++) * 1099511628211ull;
    return h;
}

#define FNV_START 14695981039346656037ull
