// SPDX-License-Identifier: MIT
// In the place of Java: calls the functions of wasm_display.c as sun.awt.wasm.WasmDisplay would, with a JNIEnv that has
// what they use, and prints what comes back. Modes: `echo` (events printed until a CLOSE), `record` (a fixed picture,
// whose final pixels go to descriptor 1 as hex), `bench <frames> <small|full>`.
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#include "jni.h"
#include "sun_awt_wasm_WasmDisplay.h"

JNIEXPORT jint JNICALL JNI_OnLoad_awt_wasm(JavaVM* vm, void* reserved); // no header declares it

#define D(name) Java_sun_awt_wasm_WasmDisplay_##name
#define N(name) sun_awt_wasm_WasmDisplay_##name

typedef struct { int length; jint* data; } Ints;
typedef struct { int length; jchar* chars; } String;

static void JNICALL setRegion(JNIEnv* e, jintArray a, jsize start, jsize len, const jint* from) {
    memcpy(((Ints*)a)->data + start, from, len * sizeof *from);
}
static jstring JNICALL newString(JNIEnv* e, const jchar* chars, jsize length) {
    String* s = malloc(sizeof *s);
    s->length = length;
    s->chars = malloc(length * sizeof *chars + 1);
    memcpy(s->chars, chars, length * sizeof *chars);
    return (jstring)s;
}
static const jchar* JNICALL stringChars(JNIEnv* e, jstring s, jboolean* copy) { return ((String*)s)->chars; }
static jsize JNICALL stringLength(JNIEnv* e, jstring s) { return ((String*)s)->length; }
static void JNICALL releaseChars(JNIEnv* e, jstring s, const jchar* c) { }
static void* JNICALL critical(JNIEnv* e, jarray a, jboolean* copy) { return ((Ints*)a)->data; }
static void JNICALL releaseCritical(JNIEnv* e, jarray a, void* p, jint mode) { }

static struct JNINativeInterface_ table = {
    .SetIntArrayRegion = setRegion, .NewString = newString, .GetStringChars = stringChars,
    .GetStringLength = stringLength, .ReleaseStringChars = releaseChars,
    .GetPrimitiveArrayCritical = critical, .ReleasePrimitiveArrayCritical = releaseCritical,
};
static const struct JNINativeInterface_* env = &table;
#define ENV (&env)

// UTF-8 to a Java string.
static jstring str(const char* utf8) {
    jchar* out = malloc(strlen(utf8) * sizeof *out + 1);
    int n = 0;
    for (const unsigned char* p = (const unsigned char*)utf8; *p;) {
        uint32_t c = *p++;
        int more = c >= 0xf0 ? 3 : c >= 0xe0 ? 2 : c >= 0xc0 ? 1 : 0;
        c &= 0x7f >> more;
        while (more--) c = c << 6 | (*p++ & 0x3f);
        if (c > 0xffff) {
            c -= 0x10000;
            out[n++] = 0xd800 | c >> 10;
            out[n++] = 0xdc00 | (c & 0x3ff);
        } else out[n++] = c;
    }
    String* s = malloc(sizeof *s);
    s->length = n;
    s->chars = out;
    return (jstring)s;
}

static void cmd(int op, int window, int a, int b, int c, int d, const char* text) {
    D(send)(ENV, NULL, op, window, a, b, c, d, text ? str(text) : NULL);
}

static void paint(int32_t* pixels, int w, int x, int y, int width, int height, int seed) {
    for (int j = y; j < y + height; j++)
        for (int i = x; i < x + width; i++)
            pixels[j * w + i] = (int32_t)(0xff000000u | ((i * 7 + seed * 31) & 255) << 16 | ((j * 5) & 255) << 8 | ((i + j + seed * 17) & 255));
}

static int present(int window, int32_t* pixels, int w, int h) {
    Ints array = {w * h, (jint*)pixels};
    return D(present)(ENV, NULL, window, (jintArray)&array, w, h, JNI_TRUE);
}

static int next(int* event, int millis) {
    static Ints into;
    into = (Ints){N(EVENT_LENGTH), (jint*)event};
    return D(nextEvent)(ENV, NULL, 0, (jintArray)&into, millis);
}

static double seconds(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec + t.tv_nsec / 1e9;
}

static void printEvent(const int* e) {
    printf("event");
    for (int i = 0; i < 9; i++) printf(" %d", e[i]);
    if (e[0] == N(TYPED) || e[0] == N(PASTE)) {
        String* s = (String*)D(eventText)(ENV, NULL, 0);
        printf(" text");
        for (int i = 0; i < s->length; i++) printf(" %04x", s->chars[i]);
    }
    printf("\n");
}

static void window(int id, int kind, int owner, const char* title, int x, int y, int w, int h) {
    cmd(N(CREATE), id, kind, owner, 0, 0, NULL);
    cmd(N(TITLE), id, 0, 0, 0, 0, title);
    cmd(N(RESIZABLE), id, 1, 0, 0, 0, NULL);
    cmd(N(BOUNDS), id, x, y, w, h, NULL);
    cmd(N(SHOW), id, 1, 0, 0, 0, NULL);
    cmd(N(ACTIVE), id, 1, 0, 0, 0, NULL);
}

// The next PRESENTED or a wake: present() that said no is tried again.
static void presentNow(int id, int32_t* pixels, int w, int h) {
    int event[N(EVENT_LENGTH)];
    while (!present(id, pixels, w, h)) if (next(event, 1000)) printEvent(event);
}

int main(int argc, char** argv) {
    const char* mode = argc > 1 ? argv[1] : "echo";
    setvbuf(stdout, NULL, _IOLBF, 0);
    JNI_OnLoad_awt_wasm(NULL, NULL);
    if (!D(isAvailable)(ENV, NULL)) {
        printf("headless\n");
        return 0;
    }
    int size = D(screenSize)(ENV, NULL);
    printf("screen %d %d at %d\n", size >> 16 & 0xffff, size & 0xffff, D(screenScale)(ENV, NULL));

    if (!strcmp(mode, "bench")) {
        int frames = atoi(argv[2]), small = !strcmp(argv[3], "small");
        int w = 1280, h = 800;
        int32_t* pixels = calloc((size_t)w * h, 4);
        paint(pixels, w, 0, 0, w, h, 0);
        window(1, 1, 0, "bench", 0, 0, w, h);
        presentNow(1, pixels, w, h);
        double start = seconds();
        for (int f = 1; f <= frames; f++) {
            if (small) paint(pixels, w, 100 + f % 500, 100, 200, 100, f);
            else paint(pixels, w, 0, 0, w, h, f);
            presentNow(1, pixels, w, h);
        }
        double took = seconds() - start;
        printf("bench %s %d frames %.2f s %.1f fps\n", argv[3], frames, took, frames / took);
        cmd(N(DISPOSE), 1, 0, 0, 0, 0, NULL);
        return 0;
    }

    int w = 64, h = 48;
    int32_t* pixels = calloc((size_t)w * h, 4);
    paint(pixels, w, 0, 0, w, h, 1);
    if (!strcmp(mode, "record")) {
        window(1, 0, 0, "Recorded \xc3\xa9 \xf0\x9d\x84\x9e", 10, 20, w, h);
        presentNow(1, pixels, w, h);
        paint(pixels, w, 7, 9, 13, 11, 3); // a rectangle narrower than the window
        presentNow(1, pixels, w, h);
        paint(pixels, w, 0, 30, w, 5, 4); // whole rows
        presentNow(1, pixels, w, h);
        cmd(N(CURSOR), 0, 2, 0, 0, 0, NULL);
        cmd(N(CLIPBOARD), 0, 0, 0, 0, 0, "copied");
        cmd(N(OPACITY), 1, 200, 0, 0, 0, NULL);
        cmd(N(BEEP), 0, 0, 0, 0, 0, NULL);
        printf("picture ");
        for (int i = 0; i < w * h; i++) printf("%06x", pixels[i] & 0xffffff);
        printf("\n");
        return 0;
    }

    window(1, 1, 0, "Echo \xc3\xa9", 10, 20, 320, 200);
    int32_t* big = calloc(320 * 200, 4);
    paint(big, 320, 0, 0, 320, 200, 2);
    presentNow(1, big, 320, 200);
    paint(big, 320, 20, 40, 30, 10, 5);
    // The page has not shown the first picture yet: refused, and woken when it has.
    int first = present(1, big, 320, 200);
    double before = seconds();
    int event[N(EVENT_LENGTH)];
    if (!first) {
        while (!present(1, big, 320, 200)) if (next(event, 5000)) printEvent(event);
        printf("refused, then taken %s\n", seconds() - before < 2 ? "soon" : "late");
    } else printf("taken at once\n");
    printf("ready\n");
    for (;;) {
        if (!next(event, 2000)) continue;
        printEvent(event);
        if (event[0] == N(PASTE)) {
            String* s = (String*)D(eventText)(ENV, NULL, 0);
            D(send)(ENV, NULL, N(CLIPBOARD), 0, 0, 0, 0, 0, (jstring)s);
        } else if (event[0] == N(RESHAPE)) {
            cmd(N(TITLE), event[1], 0, 0, 0, 0, "reshaped");
        } else if (event[0] == N(CLOSE)) {
            break;
        }
    }
    cmd(N(DISPOSE), 1, 0, 0, 0, 0, NULL);
    printf("done\n");
    return 0;
}
