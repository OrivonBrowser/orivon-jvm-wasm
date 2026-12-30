#include <jni.h>
JNIEXPORT jint JNICALL Java_FirstCallWhileBusy_first(JNIEnv *e, jclass k, jint x) { return x + 10; }
JNIEXPORT jint JNICALL Java_FirstCallWhileBusy_second(JNIEnv *e, jclass k, jint x) { return x + 20; }
