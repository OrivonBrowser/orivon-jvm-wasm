#include <jni.h>
static jclass me(JNIEnv *env) { return (*env)->FindClass(env, "JniDeep"); }
JNIEXPORT jint JNICALL Java_JniDeep_down(JNIEnv *env, jclass k, jint n) {
    if (n == 0) return 0;
    jint r = (*env)->CallStaticIntMethod(env, k, (*env)->GetStaticMethodID(env, k, "javaDown", "(I)I"), n - 1);
    return r + 1;
}
JNIEXPORT jint JNICALL Java_JniDeep_downThrow(JNIEnv *env, jclass k, jint n) {
    jint r = (*env)->CallStaticIntMethod(env, k, (*env)->GetStaticMethodID(env, k, "javaDownThrow", "(I)I"), n);
    return (*env)->ExceptionCheck(env) ? -1 : r;
}
JNIEXPORT jlong JNICALL Java_JniDeep_downArgs(JNIEnv *env, jclass k, jint n, jlong a, jdouble b, jfloat c, jobject o) {
    return (*env)->CallStaticLongMethod(env, k, (*env)->GetStaticMethodID(env, k, "javaDownArgs", "(IJDFLjava/lang/Object;)J"), n, a, b, (double)c, o);
}
JNIEXPORT void JNICALL Java_JniDeep_throwIt(JNIEnv *env, jclass k, jstring kind, jstring why) {
    const char *c = (*env)->GetStringUTFChars(env, kind, NULL), *m = (*env)->GetStringUTFChars(env, why, NULL);
    (*env)->ThrowNew(env, (*env)->FindClass(env, c), m);
    (*env)->ReleaseStringUTFChars(env, kind, c); (*env)->ReleaseStringUTFChars(env, why, m);
}
JNIEXPORT void JNICALL Java_JniDeep_callThrower(JNIEnv *env, jclass k) {
    (*env)->CallStaticVoidMethod(env, k, (*env)->GetStaticMethodID(env, k, "thrower", "()V"));
}
JNIEXPORT void JNICALL Java_JniDeep_callAndSwallow(JNIEnv *env, jclass k) {
    (*env)->CallStaticVoidMethod(env, k, (*env)->GetStaticMethodID(env, k, "thrower", "()V"));
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
}
JNIEXPORT void JNICALL Java_JniDeep_leave(JNIEnv *env, jclass k, jobject r) {
    jclass c = (*env)->FindClass(env, "java/lang/Runnable");
    (*env)->CallVoidMethod(env, r, (*env)->GetMethodID(env, c, "run", "()V"));
}
JNIEXPORT jint JNICALL Java_JniDeep_held(JNIEnv *env, jclass k, jobject cls) {
    jclass t = (*env)->FindClass(env, "java/lang/Thread");
    return (*env)->CallStaticBooleanMethod(env, t, (*env)->GetStaticMethodID(env, t, "holdsLock", "(Ljava/lang/Object;)Z"), cls);
}
JNIEXPORT jint JNICALL Java_JniDeep_heldHere(JNIEnv *env, jobject self) { return 2 * Java_JniDeep_held(env, me(env), self); }
JNIEXPORT void JNICALL Java_JniDeep_waitAndCall(JNIEnv *env, jclass k, jobject r) { Java_JniDeep_leave(env, k, r); }
JNIEXPORT void JNICALL Java_JniDeep_throwHeld(JNIEnv *env, jclass k) { (*env)->ThrowNew(env, (*env)->FindClass(env, "java/lang/RuntimeException"), "held"); }
JNIEXPORT jobject JNICALL Java_JniDeep_nil(JNIEnv *env, jclass k, jobject o) { return o; }
