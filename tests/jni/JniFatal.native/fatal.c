#include <jni.h>
#include <stdio.h>
JNIEXPORT void JNICALL Java_JniFatal_fatal(JNIEnv *env, jclass k, jstring why) {
    (*env)->FatalError(env, (*env)->GetStringUTFChars(env, why, NULL));
    printf("after FatalError\n");
}
