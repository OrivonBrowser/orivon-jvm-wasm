#include <jni.h>
JNIEXPORT jint JNICALL Java_JniPingPong_down(JNIEnv *env, jclass k, jint n) {
    if (n == 0) return 0;
    return (*env)->CallStaticIntMethod(env, k, (*env)->GetStaticMethodID(env, k, "javaDown", "(I)I"), n - 1) + 1;
}
JNIEXPORT jlong JNICALL Java_JniPingPong_downArgs(JNIEnv *env, jclass k, jint n, jlong a, jdouble b, jfloat c, jobject o) {
    return (*env)->CallStaticLongMethod(env, k, (*env)->GetStaticMethodID(env, k, "javaDownArgs", "(IJDFLjava/lang/Object;)J"), n, a, b, (double)c, o);
}
