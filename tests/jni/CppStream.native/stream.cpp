#include <jni.h>
#include <sstream>
extern "C" JNIEXPORT jstring JNICALL Java_CppStream_text(JNIEnv *env, jclass, jint n) {
    std::ostringstream o; o << "number " << n << " " << 1.5 * n << (o.good() ? "" : " bad");
    return env->NewStringUTF(o.str().c_str());
}
