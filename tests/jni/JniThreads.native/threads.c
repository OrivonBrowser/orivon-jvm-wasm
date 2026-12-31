#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
static JavaVM *vm; static jclass me; static int loads;
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *v, void *reserved) {
    vm = v; loads++;
    JNIEnv *env;
    if ((*v)->GetEnv(v, (void **)&env, JNI_VERSION_1_8) != JNI_OK) return JNI_ERR;
    return JNI_VERSION_1_8;
}
JNIEXPORT void JNICALL Java_JniThreads_onLoadSaid(JNIEnv *env, jclass k) {
    me = (*env)->NewGlobalRef(env, k);
    printf("OnLoad ran %d\n", loads); fflush(stdout);
}
struct job { int rounds, daemon, bad; };
static void *run(void *arg) {
    struct job *j = arg; JNIEnv *env;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_8) != JNI_EDETACHED) j->bad |= 1;
    jint r = j->daemon ? (*vm)->AttachCurrentThreadAsDaemon(vm, (void **)&env, NULL) : (*vm)->AttachCurrentThread(vm, (void **)&env, NULL);
    if (r != JNI_OK) { j->bad |= 2; return NULL; }
    jmethodID m = (*env)->GetStaticMethodID(env, me, "seen", "(I)V");
    for (int i = 0; i < j->rounds; i++) (*env)->CallStaticVoidMethod(env, me, m, 1);
    if ((*env)->ExceptionCheck(env)) j->bad |= 4;
    if ((*vm)->DetachCurrentThread(vm) != JNI_OK) j->bad |= 8;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_8) != JNI_EDETACHED) j->bad |= 16;
    /* Attached anew after a detach. */
    if ((*vm)->AttachCurrentThread(vm, (void **)&env, NULL) != JNI_OK) j->bad |= 32;
    (*env)->CallStaticVoidMethod(env, me, m, 1);
    (*vm)->DetachCurrentThread(vm);
    return NULL;
}
JNIEXPORT jstring JNICALL Java_JniThreads_start(JNIEnv *env, jclass k, jint n, jint rounds, jboolean daemon) {
    pthread_t t[16]; struct job j[16]; int bad = 0;
    for (int i = 0; i < n; i++) { j[i] = (struct job){ rounds, daemon, 0 }; if (pthread_create(&t[i], NULL, run, &j[i])) return (*env)->NewStringUTF(env, "no thread"); }
    for (int i = 0; i < n; i++) { pthread_join(t[i], NULL); bad |= j[i].bad; }
    char s[48]; snprintf(s, sizeof s, "threads %d bad %d", n, bad);
    return (*env)->NewStringUTF(env, s);
}
static const char *given;
static void *named(void *arg) {
    JNIEnv *env; JavaVMAttachArgs a = { JNI_VERSION_1_8, (char *)given, NULL };
    (*vm)->AttachCurrentThread(vm, (void **)&env, &a);
    (*env)->CallStaticVoidMethod(env, me, (*env)->GetStaticMethodID(env, me, "seen", "(I)V"), 0);
    (*vm)->DetachCurrentThread(vm);
    return NULL;
}
JNIEXPORT jstring JNICALL Java_JniThreads_attachArgs(JNIEnv *env, jclass k, jstring name) {
    given = (*env)->GetStringUTFChars(env, name, NULL);
    pthread_t t; pthread_create(&t, NULL, named, NULL); pthread_join(t, NULL);
    return (*env)->NewStringUTF(env, "named done");
}
/* A thread that ends attached: the VM goes on. */
static void *forgets(void *arg) { JNIEnv *env; (*vm)->AttachCurrentThreadAsDaemon(vm, (void **)&env, NULL); return NULL; }
JNIEXPORT void JNICALL Java_JniThreads_noDetach(JNIEnv *env, jclass k) { pthread_t t; pthread_create(&t, NULL, forgets, NULL); pthread_join(t, NULL); }
static void *attaches(void *arg) {
    int *n = arg; JNIEnv *env;
    for (int i = 0; i < *n; i++) {
        (*vm)->AttachCurrentThread(vm, (void **)&env, NULL);
        (*env)->CallStaticVoidMethod(env, me, (*env)->GetStaticMethodID(env, me, "seen", "(I)V"), 1);
        (*vm)->DetachCurrentThread(vm);
    }
    return NULL;
}
JNIEXPORT jlong JNICALL Java_JniThreads_stress(JNIEnv *env, jclass k, jint rounds) {
    int n = rounds / 100; pthread_t t[2];
    for (int i = 0; i < 2; i++) pthread_create(&t[i], NULL, attaches, &n);
    for (int i = 0; i < 2; i++) pthread_join(t[i], NULL);
    return n * 2;
}
/* A daemon that never ends must not keep the VM; one that is no daemon keeps it until it detaches. */
static volatile int attached;
static void *sleeper(void *arg) {
    JNIEnv *env;
    if (arg) { (*vm)->AttachCurrentThreadAsDaemon(vm, (void **)&env, NULL); attached = 1; for (;;) sleep(1); }
    (*vm)->AttachCurrentThread(vm, (void **)&env, NULL); attached = 1;
    sleep(1);
    printf("the thread of C is done\n"); fflush(stdout);
    (*vm)->DetachCurrentThread(vm);
    return NULL;
}
JNIEXPORT void JNICALL Java_JniThreads_leaveRunning(JNIEnv *env, jclass k, jboolean daemon) {
    /* A thread that is not attached yet keeps no VM, here or on a desktop: a busy computer takes long to begin one. */
    pthread_t t; attached = 0; pthread_create(&t, NULL, sleeper, daemon ? (void *)1 : NULL); pthread_detach(t); while (!attached) usleep(1000);
}
