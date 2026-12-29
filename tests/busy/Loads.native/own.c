#include <jni.h>
#include <dlfcn.h>
#include <string.h>
/* A library that loads and looks up by itself, and one function that computes long and calls nothing. */
JNIEXPORT jint JNICALL Java_Loads_00024Own_look(JNIEnv *e, jclass k, jstring path) {
  const char *p = (*e)->GetStringUTFChars(e, path, NULL);
  void *h = dlopen(p, RTLD_NOW); (*e)->ReleaseStringUTFChars(e, path, p);
  if (h == NULL) return -1;
  int (*f)(int) = (int (*)(int))dlsym(h, "right_other");
  return f == NULL ? -2 : f(4);
}
JNIEXPORT jint JNICALL Java_Loads_00024Own_missing(JNIEnv *e, jclass k) { return dlsym(RTLD_DEFAULT, "no_such_name_at_all") == NULL && dlopen("/no/such/library.so", RTLD_NOW) == NULL; }
JNIEXPORT jint JNICALL Java_Loads_00024Own_compute(JNIEnv *e, jclass k, jint rounds) {
  volatile unsigned x = 1; for (int i = 0; i < rounds; i++) for (int j = 0; j < 1000000; j++) x = x * 31 + 7;
  return x != 0;
}
JNIEXPORT jint JNICALL Java_Loads_00024Own_late(JNIEnv *e, jclass k) { return 33; }
