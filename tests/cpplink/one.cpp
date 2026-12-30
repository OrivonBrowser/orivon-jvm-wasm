#include <jni.h>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <stdexcept>
#include <string>
#include <vector>
#include <map>
#include <thread>
#include <mutex>
#include <atomic>
#include <algorithm>
#include <memory>
#include <typeinfo>
#include "two.h"

static std::string order;
struct Static { Static(const char *n) { order += n; } };
static Static first("a"), second("b");
static std::map<std::string, int> table = {{"one", 1}, {"two", 2}, {"three", 3}};
static std::vector<int> primes = [] { std::vector<int> v; for (int i = 2; v.size() < 100; i++) if (std::none_of(v.begin(), v.end(), [i](int p) { return i % p == 0; })) v.push_back(i); return v; }();

static std::atomic<int> tl_made{0}, tl_gone{0};
struct Local { int n = 7; Local() { tl_made++; } ~Local() { tl_gone++; } };
thread_local Local local;
thread_local int counter = 100;

struct Guard { int *n; ~Guard() { ++*n; } };
struct Deep : std::runtime_error { int depth; Deep(int d) : std::runtime_error("deep " + std::to_string(d)), depth(d) {} };
static void down(int n, int *unwound) { Guard g{unwound}; if (n == 0) throw Deep(42); down(n - 1, unwound); }

extern "C" int one_from_two_calls_back(int x) { return x + 1000; }

static jstring str(JNIEnv *env, const std::string &s) { return env->NewStringUTF(s.c_str()); }

extern "C" JNIEXPORT jstring JNICALL Java_Main_statics(JNIEnv *env, jclass) {
    return str(env, order + " " + std::to_string(table["two"]) + " " + std::to_string(table.size()) + " " + std::to_string(primes.back()) + " " + two_static());
}
extern "C" JNIEXPORT jstring JNICALL Java_Main_exceptions(JNIEnv *env, jclass, jint depth) {
    std::string out; // streams: tests/jni/CppStream.java
    int unwound = 0;
    try { down(depth, &unwound); } catch (const std::runtime_error &e) { out += std::string(e.what()) + " unwound " + std::to_string(unwound); }
    try { try { down(2, &unwound); } catch (...) { throw; } } catch (const Deep &e) { out += " rethrown " + std::to_string(e.depth); }
    std::exception_ptr kept;
    try { throw std::out_of_range("kept"); } catch (...) { kept = std::current_exception(); }
    try { std::rethrow_exception(kept); } catch (const std::logic_error &e) { out += std::string(" ") + e.what() + " " + std::to_string(typeid(e) == typeid(std::out_of_range)); }
    try { std::vector<int>(3).at(5); } catch (const std::out_of_range &) { out += " at"; }
    try { two_throws(5); } catch (const std::invalid_argument &e) { out += std::string(" from two: ") + e.what(); }
    try { two_throws(0); } catch (int n) { out += " int " + std::to_string(n); }
    try { throw 3.5; } catch (double d) { out += " double " + std::to_string(d); }
    static volatile size_t huge = (size_t)-64;
    try { char *volatile q = new char[huge]; delete[] q; } catch (const std::bad_alloc &) { out += " bad_alloc"; }
    std::unique_ptr<std::string> p(new std::string("owned"));
    out += " " + *p;
    return str(env, out);
}
/* A C++ exception turned into a Java one at the edge, as libraries do. */
extern "C" JNIEXPORT void JNICALL Java_Main_translated(JNIEnv *env, jclass, jint n) {
    try { down(n % 7, &n); } catch (const std::exception &e) { env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), e.what()); }
}
extern "C" JNIEXPORT jint JNICALL Java_Main_locals(JNIEnv *, jclass) { return local.n * 1000 + counter++; }
extern "C" JNIEXPORT jstring JNICALL Java_Main_threadLocals(JNIEnv *env, jclass) {
    int made = tl_made, gone = tl_gone;
    std::atomic<int> sum{0};
    std::vector<std::thread> ts;
    for (int i = 0; i < 8; i++) ts.emplace_back([&, i] { local.n += i; counter += i; sum += local.n * 1000 + counter + two_local(); });
    for (auto &t : ts) t.join();
    std::mutex m; int total = 0;
    std::vector<std::thread> more;
    for (int i = 0; i < 4; i++) more.emplace_back([&] { for (int k = 0; k < 10000; k++) { std::lock_guard<std::mutex> l(m); total++; } });
    for (auto &t : more) t.join();
    return str(env, std::to_string(sum) + " made " + std::to_string(tl_made - made) + " gone " + std::to_string(tl_gone - gone) + " total " + std::to_string(total));
}
extern "C" JNIEXPORT jstring JNICALL Java_Main_across(JNIEnv *env, jclass, jint x) {
    Shape *s = two_shape(x);
    std::string r = s->name() + " " + std::to_string(s->area()) + " " + (dynamic_cast<Square *>(s) ? "square" : "other") + " " + std::to_string(two_calls_back(x)) + " " + std::to_string(++two_global);
    delete s;
    return str(env, r);
}
extern "C" JNIEXPORT jstring JNICALL Java_Main_libc(JNIEnv *env, jclass) {
    char b[200];
    const char *e = getenv("HOME");
    snprintf(b, sizeof b, "%d %s %.3f %lld %zu %s", atoi("77"), e && *e ? "home" : "none", strtod("2.5e3", nullptr), 1LL << 40, strlen("abc"), std::string(3, 'x').c_str());
    return str(env, b);
}
