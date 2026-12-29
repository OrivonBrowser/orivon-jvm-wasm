#include <jni.h>
#include <unistd.h>
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *v, void *reserved) { usleep(200000); return JNI_VERSION_1_8; }
JNIEXPORT jint JNICALL Java_Loads_00024Slow_value(JNIEnv *e, jclass k) { return 11; }
