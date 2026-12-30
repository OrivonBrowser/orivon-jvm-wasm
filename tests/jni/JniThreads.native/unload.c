#include <jni.h>
#include <stdio.h>
static int count;
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *v, void *r) { printf("unload: OnLoad\n"); fflush(stdout); return JNI_VERSION_1_8; }
JNIEXPORT void JNICALL JNI_OnUnload(JavaVM *v, void *r) { printf("unload: OnUnload after %d\n", count); fflush(stdout); }
JNIEXPORT jint JNICALL Java_JniThreads_00024Unload_ping(JNIEnv *env, jclass k) { return ++count; }
