#include <jni.h>
JNIEXPORT jstring JNICALL Java_Unpacked_from(JNIEnv *env, jclass c) { return (*env)->NewStringUTF(env, "the library answers"); }
