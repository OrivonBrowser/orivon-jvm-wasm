/*
 * browser-jvm: AWT for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */

// The native half of sun.awt.wasm.WasmDisplay, which JavaFX uses too: carries windows' pixels and
// commands to the page, and the user's input back, over the stream at descriptor 3 (INTERFACES J2).
//
// Little endian: u32 length of what follows the first 8 bytes, u32 type, payload. A thread of this
// file reads what the page sends and nothing else does; whoever writes holds writeLock, so messages
// are never mixed. The reading thread never writes, so a page that writes while Java writes cannot
// stop both.
//
// Without ORIVON_JVM_WINDOWS=1, or without a stream at descriptor 3, AWT is headless and JavaFX does
// not start. Once the page has closed the stream, windows are no longer shown and no events come.
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/uio.h>
#include <time.h>
#include <unistd.h>

#include "jni.h"
#include "sun_awt_wasm_WasmDisplay.h"

#define EVENT_LENGTH sun_awt_wasm_WasmDisplay_EVENT_LENGTH
#define WINDOWS_FD 3
// How long Java waits for the page to say how large it is, which it does first.
#define FIRST_SCREEN_SECONDS 30

enum { SCREEN = 1, EVENT = 2, PRESENTED = 3, COMMAND = 17, PIXELS = 18 };
#define MAX_UNITS (1 << 24)

JNIEXPORT jint JNICALL JNI_OnLoad_awt_wasm(JavaVM* vm, void* reserved) {
    // The page's stream is Java's alone: a program Java starts would otherwise read and write it too.
    const char* on = getenv("ORIVON_JVM_WINDOWS");
    if (on && strcmp(on, "1") == 0) fcntl(WINDOWS_FD, F_SETFD, FD_CLOEXEC);
    return JNI_VERSION_1_8;
}

// ---- input ----

typedef struct Event {
    struct Event* next;
    int32_t data[EVENT_LENGTH];
    uint16_t* text;
    int length;
} Event;

// One for AWT and one for JavaFX, each read by one thread.
typedef struct Queue {
    pthread_cond_t arrived;
    Event *first, *last;
    int used;  // somebody reads it
    int woken; // by wake()
    // The text of the event nextEvent returned last. The reading thread only.
    uint16_t* text;
    int textLength;
} Queue;

static pthread_mutex_t queueLock = PTHREAD_MUTEX_INITIALIZER;
static Queue queues[2] = {{.arrived = PTHREAD_COND_INITIALIZER}, {.arrived = PTHREAD_COND_INITIALIZER}};

static int toolkitOf(int window) {
    return window > sun_awt_wasm_WasmDisplay_JAVAFX_WINDOWS;
}

// Takes `text`. Caller holds queueLock.
static void add(Queue* q, const int32_t* data, uint16_t* text, int length) {
    if (data[0] == sun_awt_wasm_WasmDisplay_MOUSE && q->last && q->last->data[0] == data[0]
        && q->last->data[1] == data[1] && (data[2] == 503 || data[2] == 506) && q->last->data[2] == data[2]
        && q->last->data[6] == data[6]) {
        // A move that nobody has seen yet: only the latest matters.
        memcpy(q->last->data, data, sizeof q->last->data);
        free(text);
    } else {
        Event* event = calloc(1, sizeof(Event));
        if (!event) {
            free(text);
            return;
        }
        memcpy(event->data, data, sizeof event->data);
        event->text = text;
        event->length = length;
        if (q->last) q->last->next = event;
        else q->first = event;
        q->last = event;
    }
    pthread_cond_signal(&q->arrived);
}

static void deliver(const int32_t* data, uint16_t* text, int length) {
    pthread_mutex_lock(&queueLock);
    int window = data[1];
    int first = window ? toolkitOf(window) : 0, last = window ? first : 1;
    for (int i = first; i <= last; i++) {
        // What is for no window in particular is for both, if they have started.
        if (!window && !queues[i].used) continue;
        uint16_t* copy = NULL;
        if (text && i == last) {
            copy = text;
            text = NULL;
        } else if (text && (copy = malloc(length * sizeof *copy + 1))) {
            memcpy(copy, text, length * sizeof *copy);
        }
        add(&queues[i], data, copy, copy ? length : 0);
    }
    pthread_mutex_unlock(&queueLock);
    free(text);
}

JNIEXPORT jboolean JNICALL
Java_sun_awt_wasm_WasmDisplay_nextEvent(JNIEnv* env, jclass cls, jint toolkit, jintArray into, jint millis) {
    Queue* q = &queues[toolkit];
    struct timespec until;
    clock_gettime(CLOCK_REALTIME, &until);
    until.tv_nsec += (millis % 1000) * 1000000L;
    until.tv_sec += millis / 1000 + until.tv_nsec / 1000000000L;
    until.tv_nsec %= 1000000000L;

    pthread_mutex_lock(&queueLock);
    q->used = 1;
    while (!q->first && !q->woken && millis && pthread_cond_timedwait(&q->arrived, &queueLock, &until) != ETIMEDOUT) { }
    q->woken = 0;
    Event* event = q->first;
    if (event && !(q->first = event->next)) q->last = NULL;
    pthread_mutex_unlock(&queueLock);

    if (!event) return JNI_FALSE;
    free(q->text);
    q->text = event->text;
    q->textLength = event->length;
    (*env)->SetIntArrayRegion(env, into, 0, EVENT_LENGTH, (const jint*)event->data);
    free(event);
    return JNI_TRUE;
}

static void wake(int toolkit) {
    pthread_mutex_lock(&queueLock);
    queues[toolkit].woken = 1;
    pthread_cond_signal(&queues[toolkit].arrived);
    pthread_mutex_unlock(&queueLock);
}

JNIEXPORT void JNICALL Java_sun_awt_wasm_WasmDisplay_wake(JNIEnv* env, jclass cls, jint toolkit) {
    wake(toolkit);
}

JNIEXPORT jstring JNICALL Java_sun_awt_wasm_WasmDisplay_eventText(JNIEnv* env, jclass cls, jint toolkit) {
    static const jchar empty;
    Queue* q = &queues[toolkit];
    return (*env)->NewString(env, q->text ? (const jchar*)q->text : &empty, q->textLength);
}

// ---- windows ----

typedef struct Window {
    struct Window* next;
    int id, width, height;
    uint32_t* pixels;   // as the page has them, RGBA
    int waiting;        // the page has not shown the last ones yet
} Window;

static pthread_mutex_t windowsLock = PTHREAD_MUTEX_INITIALIZER;
static Window* windows;

static Window* findWindow(int id) {
    Window* w = windows;
    while (w && w->id != id) w = w->next;
    return w;
}

static void forget(int id) {
    pthread_mutex_lock(&windowsLock);
    for (Window** at = &windows; *at; at = &(*at)->next) {
        if ((*at)->id != id) continue;
        Window* gone = *at;
        *at = gone->next;
        free(gone->pixels);
        free(gone);
        break;
    }
    pthread_mutex_unlock(&windowsLock);
}

static void presented(int id) {
    pthread_mutex_lock(&windowsLock);
    Window* w = findWindow(id);
    if (w) w->waiting = 0;
    pthread_mutex_unlock(&windowsLock);
    // It may have drawn since, and would look only when its wait for events ends.
    if (w) wake(toolkitOf(id));
}

// ---- the stream ----

static pthread_mutex_t stateLock = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t stateChanged = PTHREAD_COND_INITIALIZER;
static int screenWidth, screenHeight; // 0 until the page says
static int screenScale = 100;         // device pixels to one of the page's, times 100
static int streamState;               // 0 not looked, 1 open, -1 none
static atomic_int gone;               // the page has closed the stream

static int readAll(void* into, size_t count) {
    char* at = into;
    while (count) {
        ssize_t n = read(WINDOWS_FD, at, count);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) return 0;
        at += n;
        count -= n;
    }
    return 1;
}

static int skip(size_t count) {
    char buffer[4096];
    while (count) {
        size_t n = count < sizeof buffer ? count : sizeof buffer;
        if (!readAll(buffer, n)) return 0;
        count -= n;
    }
    return 1;
}

static void lost(const char* why) {
    if (atomic_exchange(&gone, 1)) return;
    fprintf(stderr, "orivon windows: %s\n", why);
    pthread_mutex_lock(&stateLock);
    pthread_cond_broadcast(&stateChanged);
    pthread_mutex_unlock(&stateLock);
}

static void* reader(void* unused) {
    for (;;) {
        uint32_t head[2];
        if (!readAll(head, sizeof head)) break;
        uint32_t length = head[0], type = head[1];
        if (type == SCREEN && length >= 8) {
            // A page that says no scale means one to one.
            int32_t size[3] = {0, 0, 100};
            size_t said = length < sizeof size ? 8 : sizeof size;
            if (!readAll(size, said) || !skip(length - said)) break;
            if (size[2] < 1) size[2] = 100;
            pthread_mutex_lock(&stateLock);
            int again = screenWidth != 0;
            screenWidth = size[0] > 0 ? size[0] : 1;
            screenHeight = size[1] > 0 ? size[1] : 1;
            screenScale = size[2];
            pthread_cond_broadcast(&stateChanged);
            pthread_mutex_unlock(&stateLock);
            if (again) {
                int32_t event[EVENT_LENGTH] = {sun_awt_wasm_WasmDisplay_SCREEN, 0, size[0], size[1], size[2]};
                deliver(event, NULL, 0);
            }
        } else if (type == EVENT) {
            struct { int32_t data[EVENT_LENGTH]; int32_t units; } message;
            if (length < sizeof message || !readAll(&message, sizeof message)) break;
            int32_t units = message.units;
            size_t bytes = units > 0 ? (size_t)units * 2 : 0;
            if (units < -1 || units > MAX_UNITS || length != sizeof message + bytes) {
                lost("the page sent an event of the wrong length");
                return NULL;
            }
            uint16_t* text = NULL;
            if (units >= 0) {
                if (!(text = malloc(bytes + 1)) || !readAll(text, bytes)) {
                    free(text);
                    break;
                }
            }
            deliver(message.data, text, units > 0 ? units : 0);
        } else if (type == PRESENTED && length >= 4) {
            int32_t window;
            if (!readAll(&window, sizeof window) || !skip(length - 4)) break;
            presented(window);
        } else if (length > (1u << 28)) {
            lost("the page sent what is not this protocol");
            return NULL;
        } else if (!skip(length)) {
            break;
        }
    }
    lost("the page has closed the windows' stream");
    return NULL;
}

static void openStream(void) {
    streamState = -1;
    const char* on = getenv("ORIVON_JVM_WINDOWS");
    if (!on || strcmp(on, "1") != 0) return;
    struct stat what;
    // A program Java started has the variable and not the stream: what it finds at 3 is a file of its own.
    if (fstat(WINDOWS_FD, &what) || S_ISREG(what.st_mode) || S_ISDIR(what.st_mode) || S_ISCHR(what.st_mode)) {
        fprintf(stderr, "orivon windows: ORIVON_JVM_WINDOWS=1 but descriptor 3 is no stream; running without windows\n");
        return;
    }
    fcntl(WINDOWS_FD, F_SETFD, FD_CLOEXEC);
    pthread_t thread;
    if (pthread_create(&thread, NULL, reader, NULL)) {
        fprintf(stderr, "orivon windows: no thread to read the page; running without windows\n");
        return;
    }
    pthread_detach(thread);
    struct timespec until;
    clock_gettime(CLOCK_REALTIME, &until);
    until.tv_sec += FIRST_SCREEN_SECONDS;
    while (!screenWidth && !atomic_load(&gone)) {
        if (pthread_cond_timedwait(&stateChanged, &stateLock, &until) == ETIMEDOUT) break;
    }
    if (!screenWidth) {
        fprintf(stderr, "orivon windows: the page did not say how large it is; running without windows\n");
        return;
    }
    streamState = 1;
}

static int available(void) {
    pthread_mutex_lock(&stateLock);
    if (!streamState) openStream();
    int yes = streamState == 1;
    pthread_mutex_unlock(&stateLock);
    return yes;
}

// ---- writing ----

static pthread_mutex_t writeLock = PTHREAD_MUTEX_INITIALIZER;

// Writes both parts whole. Takes the lock itself.
static void writeMessage(const void* head, size_t headLength, const void* body, size_t bodyLength) {
    struct iovec parts[2] = {{(void*)head, headLength}, {(void*)body, bodyLength}};
    int first = 0;
    pthread_mutex_lock(&writeLock);
    while (!atomic_load(&gone) && first < 2) {
        ssize_t n = writev(WINDOWS_FD, parts + first, 2 - first);
        if (n < 0 && errno == EINTR) continue;
        if (n < 0) {
            lost("the page no longer reads the windows' stream");
            break;
        }
        while (first < 2 && (size_t)n >= parts[first].iov_len) n -= parts[first++].iov_len;
        if (first < 2) {
            parts[first].iov_base = (char*)parts[first].iov_base + n;
            parts[first].iov_len -= n;
        }
    }
    pthread_mutex_unlock(&writeLock);
}

// ---- commands ----

JNIEXPORT jboolean JNICALL Java_sun_awt_wasm_WasmDisplay_isAvailable(JNIEnv* env, jclass cls) {
    return available();
}

JNIEXPORT jint JNICALL Java_sun_awt_wasm_WasmDisplay_screenSize(JNIEnv* env, jclass cls) {
    if (!available()) return 0;
    pthread_mutex_lock(&stateLock);
    jint size = (jint)((uint32_t)screenWidth << 16 | (uint32_t)(screenHeight & 0xffff));
    pthread_mutex_unlock(&stateLock);
    return size;
}

JNIEXPORT jint JNICALL Java_sun_awt_wasm_WasmDisplay_screenScale(JNIEnv* env, jclass cls) {
    if (!available()) return 100;
    pthread_mutex_lock(&stateLock);
    jint scale = screenScale;
    pthread_mutex_unlock(&stateLock);
    return scale;
}

JNIEXPORT void JNICALL
Java_sun_awt_wasm_WasmDisplay_send(JNIEnv* env, jclass cls, jint op, jint window, jint a, jint b, jint c, jint d,
                                   jstring string) {
    if (!available()) return;
    if (op == sun_awt_wasm_WasmDisplay_DISPOSE) forget(window);
    const jchar* chars = string ? (*env)->GetStringChars(env, string, NULL) : NULL;
    int units = chars ? (*env)->GetStringLength(env, string) : -1;
    if (units > MAX_UNITS) units = MAX_UNITS;
    size_t bytes = units > 0 ? (size_t)units * 2 : 0;
    struct { uint32_t length, type; int32_t op, window, a, b, c, d, units; } head = {
        (uint32_t)(28 + bytes), COMMAND, op, window, a, b, c, d, units};
    writeMessage(&head, sizeof head, chars, bytes);
    if (chars) (*env)->ReleaseStringChars(env, string, chars);
}

// ---- pixels ----

// A row as the page takes it, and whether it is another than `had`. No branch: the compiler makes vectors of it.
static uint32_t convertRow(uint32_t* restrict to, const uint32_t* restrict from, const uint32_t* restrict had, int count, uint32_t alpha) {
    uint32_t changed = 0;
    for (int x = 0; x < count; x++) {
        uint32_t argb = from[x] | alpha;
        to[x] = (argb & 0xff00ff00u) | ((argb >> 16) & 0xff) | ((argb & 0xff) << 16);
        changed |= to[x] ^ had[x];
    }
    return changed;
}

// Calls for one window come one at a time (WasmWindow.surfaceLock), and not
// after its disposal.
JNIEXPORT jboolean JNICALL
Java_sun_awt_wasm_WasmDisplay_present(JNIEnv* env, jclass cls, jint id, jintArray array, jint width, jint height,
                                      jboolean opaque) {
    if (!available() || atomic_load(&gone) || width <= 0 || height <= 0) return JNI_TRUE; // nothing to show it on
    pthread_mutex_lock(&windowsLock);
    Window* w = findWindow(id);
    if (!w && (w = calloc(1, sizeof(Window)))) {
        w->id = id;
        w->next = windows;
        windows = w;
    }
    int waiting = w && w->waiting;
    pthread_mutex_unlock(&windowsLock);
    if (!w) return JNI_TRUE;
    if (waiting) return JNI_FALSE;

    int all = w->width != width || w->height != height;
    if (all) {
        free(w->pixels);
        w->pixels = malloc(((size_t)height + 1) * width * 4); // the last row is for the one being converted
        w->width = width;
        w->height = height;
        if (!w->pixels) {
            w->width = 0;
            return JNI_TRUE; // no memory: nothing to show, now or later
        }
    }
    uint32_t alpha = opaque ? 0xff000000u : 0;
    int left = width, top = height, right = 0, bottom = 0;
    const uint32_t* source = (*env)->GetPrimitiveArrayCritical(env, array, NULL);
    if (!source) return JNI_FALSE;
    for (int y = 0; y < height; y++) {
        uint32_t* to = w->pixels + (size_t)y * width;
        uint32_t* row = w->pixels + (size_t)height * width;
        if (!convertRow(row, source + (size_t)y * width, to, width, alpha) && !all) continue;
        int x0 = 0, x1 = width;
        if (!all) {
            while (to[x0] == row[x0]) x0++;
            while (to[x1 - 1] == row[x1 - 1]) x1--;
        }
        memcpy(to + x0, row + x0, (size_t)(x1 - x0) * 4);
        if (x0 < left) left = x0;
        if (x1 > right) right = x1;
        if (y < top) top = y;
        bottom = y + 1;
    }
    (*env)->ReleasePrimitiveArrayCritical(env, array, (void*)source, JNI_ABORT);
    if (!bottom) return JNI_TRUE; // drawn, but the same as before

    int cut = right - left, rows = bottom - top;
    size_t bytes = (size_t)cut * rows * 4;
    struct { uint32_t length, type; int32_t window, width, height, x, y, w, h; } head = {
        (uint32_t)(28 + bytes), PIXELS, id, width, height, left, top, cut, rows};
    uint32_t* packed = NULL;
    const uint32_t* body = w->pixels + (size_t)top * width + left;
    if (cut != width) {
        // The rows of the rectangle without a gap.
        if (!(packed = malloc(bytes))) {
            w->width = 0; // send it all again
            return JNI_FALSE;
        }
        for (int y = 0; y < rows; y++) memcpy(packed + (size_t)y * cut, body + (size_t)y * width, (size_t)cut * 4);
        body = packed;
    }
    // Before the write: the page may answer while it is still being written.
    pthread_mutex_lock(&windowsLock);
    w->waiting = 1;
    pthread_mutex_unlock(&windowsLock);
    writeMessage(&head, sizeof head, body, bytes);
    free(packed);
    return JNI_TRUE;
}
