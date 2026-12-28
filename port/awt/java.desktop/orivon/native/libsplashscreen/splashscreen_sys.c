/*
 * Splash screen for a web page: there is no window to show before Java starts, so none is shown. The image
 * decoders are kept, and SplashScreen answers as on a system where no splash was asked for. Licensed like
 * OpenJDK, under the GNU General Public License version 2 with the "Classpath" exception.
 */
#include <sys/time.h>

#include "splashscreen_impl.h"

int SplashInitPlatform(Splash * splash) {
    return 0; /* SplashInit answers that no splash screen can be shown. */
}

void SplashCleanupPlatform(Splash * splash) {
}

void SplashDonePlatform(Splash * splash) {
}

void SplashCreateThread(Splash * splash) {
}

void SplashClosePlatform(Splash * splash) {
}

void SplashUpdate(Splash * splash) {
}

void SplashReconfigure(Splash * splash) {
}

/* A Splash built for no platform has no lock of its own, and there is only one. */
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;

void SplashLock(Splash * splash) {
    pthread_mutex_lock(&lock);
}

void SplashUnlock(Splash * splash) {
    pthread_mutex_unlock(&lock);
}

void SplashInitFrameShape(Splash * splash, int imageIndex) {
}

unsigned SplashTime(void) {
    struct timeval tv;
    gettimeofday(&tv, NULL);
    return (unsigned) (tv.tv_sec * 1000 + tv.tv_usec / 1000);
}

/* A file or jar name, as the bytes the caller gave: the locale's charset is UTF-8. */
char *SplashConvertStringAlloc(const char *in, int *size) {
    char *copy = in ? strdup(in) : NULL;
    if (size) *size = copy ? (int) strlen(copy) : 0;
    return copy;
}

jboolean SplashGetScaledImageName(const char *jarName, const char *fileName, float *scaleFactor,
                                  char *scaledImgName, const size_t scaledImageNameLength) {
    *scaleFactor = 1;
    return JNI_FALSE;
}
