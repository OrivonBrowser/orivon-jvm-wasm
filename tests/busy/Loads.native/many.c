#include <jni.h>
/* 256 native methods, n00 to nff, of which each is looked up once. */
#define ONE(n) JNIEXPORT jint JNICALL Java_Loads_00024Many_n##n(JNIEnv *e, jclass k, jint x) { return x + 0x##n; }
#define ROW(r) ONE(r##0) ONE(r##1) ONE(r##2) ONE(r##3) ONE(r##4) ONE(r##5) ONE(r##6) ONE(r##7) ONE(r##8) ONE(r##9) ONE(r##a) ONE(r##b) ONE(r##c) ONE(r##d) ONE(r##e) ONE(r##f)
ROW(0) ROW(1) ROW(2) ROW(3) ROW(4) ROW(5) ROW(6) ROW(7) ROW(8) ROW(9) ROW(a) ROW(b) ROW(c) ROW(d) ROW(e) ROW(f)
