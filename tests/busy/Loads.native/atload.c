#include <jni.h>
#include <pthread.h>
#include <string.h>
/* What runs as the library is loaded, before dlopen returns: a call of Java, a thread that is waited for, one that calls Java. */
static JavaVM *vm; static int from_thread;
static int call_java(const char *name) {
  JNIEnv *env; jint got = (*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_8);
  if (got == JNI_EDETACHED && (*vm)->AttachCurrentThread(vm, (void **)&env, NULL) != JNI_OK) return -1;
  jclass k = (*env)->FindClass(env, "Loads$Hub");
  if (k == NULL) { (*env)->ExceptionDescribe(env); return -2; }
  jint answer = (*env)->CallStaticIntMethod(env, k, (*env)->GetStaticMethodID(env, k, name, "()I"));
  if (got == JNI_EDETACHED) (*vm)->DetachCurrentThread(vm);
  return answer;
}
static void *count(void *p) { *(int *)p += 1; return NULL; }
static int answers[3];
__attribute__((constructor)) static void begin(void) {
  jsize n = 0; JNI_GetCreatedJavaVMs(&vm, 1, &n);
  if (n == 1) answers[0] = call_java("fromC");
  pthread_t t; if (pthread_create(&t, NULL, count, &from_thread) == 0) pthread_join(t, NULL);
  answers[1] = from_thread;
}
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *v, void *reserved) { vm = v; answers[2] = call_java("fromC"); return JNI_VERSION_1_8; }
JNIEXPORT jint JNICALL Java_Loads_00024AtLoad_answer(JNIEnv *e, jclass k, jint i) { return answers[i]; }
