#include <jni.h>
#include <cstdio>
#define FAR __attribute__((noinline))
struct Four { int a, b, c, d; };
struct Point { double x, y, z; };
// Each writes over its own frame before it reads what it was given.
static FAR void fill(volatile int* p, int n) { for (int i = 0; i < n; i++) p[i] = 7777; }
static FAR jstring say(JNIEnv* env, Four f) { volatile int over[64]; fill(over, 64); char s[100]; snprintf(s, sizeof s, "%d %d %d %d", f.a, f.b, f.c, f.d); return env->NewStringUTF(s); }
static FAR jstring hand(JNIEnv* env, const Four& f) { return say(env, f); }
static FAR double sum(Point p) { volatile int over[64]; fill(over, 64); return p.x + p.y * 2 + p.z * 4; }
static FAR double by(const Point& p) { return sum(p); }
static FAR jstring last(JNIEnv* env, const Four& f) { Four g = {f.d, f.c, f.b, f.a}; return hand(env, g); }
extern "C" {
JNIEXPORT jstring JNICALL Java_CppLastCall_copied(JNIEnv* env, jclass, jint a, jint b, jint c, jint d) { Four f = {a, b, c, d}; return hand(env, f); }
JNIEXPORT jdouble JNICALL Java_CppLastCall_summed(JNIEnv*, jclass, jdouble x, jdouble y, jdouble z) { Point p = {x, y, z}; return by(p); }
JNIEXPORT jstring JNICALL Java_CppLastCall_thrice(JNIEnv* env, jclass, jint n) { Four f = {n, n + 1, n + 2, n + 3}; return last(env, f); }
}
