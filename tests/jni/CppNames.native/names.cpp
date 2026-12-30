#include <jni.h>
#include <cstdio>
#include <vector>
// Classes with the names, and the functions with the signatures, of some of HotSpot's.
struct Mutex { int n = 0; void lock(); void unlock(); };
inline __attribute__((noinline)) void Mutex::lock() { n += 1; }
inline __attribute__((noinline)) void Mutex::unlock() { n += 10; }
struct elapsedTimer { int n = 0; void start(); void stop(); double seconds() const; };
inline __attribute__((noinline)) void elapsedTimer::start() { n = 5; }
inline __attribute__((noinline)) void elapsedTimer::stop() { n *= 2; }
inline __attribute__((noinline)) double elapsedTimer::seconds() const { return n / 4.0; }
struct Klass { int kind = 3; Klass(); virtual ~Klass() {} virtual bool is_klass() const; virtual int type() const { return kind; } };
inline __attribute__((noinline)) Klass::Klass() { kind = 8; }
inline __attribute__((noinline)) bool Klass::is_klass() const { return false; }
struct outputStream { int at = 0; void cr(); void fill_to(int col); };
inline __attribute__((noinline)) void outputStream::cr() { at = -1; }
inline __attribute__((noinline)) void outputStream::fill_to(int col) { at = col; }
extern "C" JNIEXPORT jstring JNICALL Java_CppNames_all(JNIEnv *env, jclass) {
    Mutex m; m.lock(); m.unlock();
    elapsedTimer t; t.start(); t.stop();
    Klass *k = new Klass();
    outputStream o; o.fill_to(7); int filled = o.at; o.cr();
    char text[100]; snprintf(text, sizeof text, "%d %.2f %d %d %d %d", m.n, t.seconds(), k->type(), k->is_klass(), filled, o.at);
    delete k;
    return env->NewStringUTF(text);
}
