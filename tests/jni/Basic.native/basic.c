#include <jni.h>
#include <pthread.h>
#include <stdlib.h>
#include <string.h>

static JavaVM *vm;

static jint registered(JNIEnv *env, jclass c, jint x) { return x * 3; }

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *jvm, void *reserved) {
	JNIEnv *env;
	vm = jvm;
	if ((*jvm)->GetEnv(jvm, (void **)&env, JNI_VERSION_1_8) != JNI_OK) return JNI_ERR;
	jclass c = (*env)->FindClass(env, "Basic");
	JNINativeMethod m = {"registered", "(I)I", (void *)registered};
	if (!c || (*env)->RegisterNatives(env, c, &m, 1)) return JNI_ERR;
	return JNI_VERSION_1_8;
}

JNIEXPORT jint JNICALL Java_Basic_add(JNIEnv *env, jclass c, jint a, jint b) { return a + b; }

JNIEXPORT jlong JNICALL Java_Basic_wide(JNIEnv *env, jclass c, jlong a, jdouble b, jfloat f, jshort d, jbyte e, jchar ch, jboolean g) {
	return a + (jlong)(b * 1000) + (jlong)(f * 100) + d + e + ch + g;
}

JNIEXPORT jstring JNICALL Java_Basic_greet(JNIEnv *env, jclass c, jstring who) {
	const char *u = (*env)->GetStringUTFChars(env, who, 0);
	char *s = malloc(strlen(u) + 16);
	strcpy(s, "hello ");
	strcat(s, u);
	(*env)->ReleaseStringUTFChars(env, who, u);
	jstring r = (*env)->NewStringUTF(env, s);
	free(s);
	return r;
}

JNIEXPORT jlong JNICALL Java_Basic_sum(JNIEnv *env, jclass c, jintArray a) {
	jsize n = (*env)->GetArrayLength(env, a);
	jint *p = (*env)->GetIntArrayElements(env, a, 0);
	jlong s = 0;
	for (jsize i = 0; i < n; i++) s += p[i];
	(*env)->ReleaseIntArrayElements(env, a, p, JNI_ABORT);
	return s;
}

JNIEXPORT void JNICALL Java_Basic_reverse(JNIEnv *env, jclass c, jbyteArray a) {
	jsize n = (*env)->GetArrayLength(env, a);
	jbyte *p = (*env)->GetPrimitiveArrayCritical(env, a, 0);
	for (jsize i = 0; i < n / 2; i++) { jbyte t = p[i]; p[i] = p[n - 1 - i]; p[n - 1 - i] = t; }
	(*env)->ReleasePrimitiveArrayCritical(env, a, p, 0);
}

JNIEXPORT void JNICALL Java_Basic_fill(JNIEnv *env, jclass c, jobject b) {
	unsigned char *p = (*env)->GetDirectBufferAddress(env, b);
	jlong n = (*env)->GetDirectBufferCapacity(env, b);
	for (jlong i = 0; i < n; i++) p[i] = (unsigned char)(i * 3 + 1);
}

JNIEXPORT jobject JNICALL Java_Basic_wrap(JNIEnv *env, jclass c) {
	static char text[] = "native";
	return (*env)->NewDirectByteBuffer(env, text, 6);
}

JNIEXPORT void JNICALL Java_Basic_fail(JNIEnv *env, jclass c, jstring why) {
	const char *u = (*env)->GetStringUTFChars(env, why, 0);
	(*env)->ThrowNew(env, (*env)->FindClass(env, "java/lang/IllegalStateException"), u);
	(*env)->ReleaseStringUTFChars(env, why, u);
}

JNIEXPORT jint JNICALL Java_Basic_callback(JNIEnv *env, jclass c, jobject op, jint times) {
	jmethodID m = (*env)->GetMethodID(env, (*env)->GetObjectClass(env, op), "applyAsInt", "(II)I");
	jint acc = 0;
	for (jint i = 0; i < times; i++) {
		acc = (*env)->CallIntMethod(env, op, m, acc, i);
		if ((*env)->ExceptionCheck(env)) return 0;
	}
	return acc;
}

struct job { jobject target; jmethodID ping; int n; };

static void *run(void *p) {
	struct job *j = p;
	JNIEnv *env;
	if ((*vm)->AttachCurrentThread(vm, (void **)&env, 0) != JNI_OK) return 0;
	(*env)->CallVoidMethod(env, j->target, j->ping, j->n);
	(*vm)->DetachCurrentThread(vm);
	return p;
}

JNIEXPORT jint JNICALL Java_Basic_threads(JNIEnv *env, jclass c, jint count, jobject target) {
	pthread_t t[64];
	struct job j[64];
	jobject g = (*env)->NewGlobalRef(env, target);
	jmethodID ping = (*env)->GetMethodID(env, (*env)->GetObjectClass(env, target), "ping", "(I)V");
	for (int i = 0; i < count; i++) {
		j[i] = (struct job){g, ping, i + 1};
		pthread_create(&t[i], 0, run, &j[i]);
	}
	int done = 0;
	for (int i = 0; i < count; i++) { void *r; pthread_join(t[i], &r); done += r != 0; }
	(*env)->DeleteGlobalRef(env, g);
	return done;
}
