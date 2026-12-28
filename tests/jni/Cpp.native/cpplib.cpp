#include <jni.h>
#include <atomic>
#include <map>
#include <mutex>
#include <sstream>
#include <stdexcept>
#include <string>
#include <thread>
#include <vector>

namespace {
struct Global {
	std::vector<int> v;
	Global() : v(7, 6) {}
} global;
thread_local std::string scratch;

std::string str(JNIEnv *env, jstring s) {
	const char *u = env->GetStringUTFChars(s, nullptr);
	std::string r(u);
	env->ReleaseStringUTFChars(s, u);
	return r;
}
void dive(int depth) {
	std::string hold(64, 'x');
	if (depth == 0) throw std::out_of_range("bottom");
	dive(depth - 1);
}
}

extern "C" JNIEXPORT jint JNICALL Java_Cpp_constructed(JNIEnv *, jclass) {
	return static_cast<jint>(global.v.size()) * global.v[0];
}

extern "C" JNIEXPORT jstring JNICALL Java_Cpp_words(JNIEnv *env, jclass, jstring text) {
	std::istringstream in(str(env, text));
	std::map<std::string, int> count;
	for (std::string w; in >> w;) ++count[w];
	std::ostringstream out;
	for (auto &[w, n] : count) out << w << '=' << n << ' ';
	return env->NewStringUTF(out.str().c_str());
}

extern "C" JNIEXPORT jstring JNICALL Java_Cpp_thrown(JNIEnv *env, jclass, jint depth) {
	// Not inside the catch: see notes/host-faults/tls-first-use-in-catch.cpp.
	std::string said;
	try {
		dive(depth);
	} catch (const std::exception &e) {
		said = "caught " + std::string(e.what()) + " at " + std::to_string(depth);
	}
	scratch = said;
	return env->NewStringUTF(scratch.c_str());
}

extern "C" JNIEXPORT jint JNICALL Java_Cpp_parallel(JNIEnv *, jclass, jint threads, jint each) {
	std::atomic<int> total{0};
	std::mutex m;
	std::vector<int> done;
	std::vector<std::thread> t;
	for (int i = 0; i < threads; i++)
		t.emplace_back([&, i] {
			for (int k = 0; k < each; k++) total.fetch_add(1);
			std::lock_guard<std::mutex> g(m);
			done.push_back(i);
		});
	for (auto &x : t) x.join();
	return total + static_cast<int>(done.size());
}
