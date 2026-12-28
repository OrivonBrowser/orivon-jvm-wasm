// Starts a program as ProcessBuilder does: libjava's own forkAndExec with a stand-in for the JVM's JNI, through jspawnhelper.
//   orivon-cc -I$JDK/src/java.base/share/native/include -I$JDK/src/java.base/unix/native/include spawn-helper.c <libjava.a> -Wl,--unresolved-symbols=ignore-all -o t.wasm
//   t.wasm <jspawnhelper> <folder> <program> [arguments]
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/wait.h>
#include <time.h>
#include <unistd.h>
JNIEXPORT void JNICALL Java_java_lang_ProcessImpl_init(JNIEnv *, jclass);
JNIEXPORT jint JNICALL Java_java_lang_ProcessImpl_forkAndExec(JNIEnv *, jobject, jint, jbyteArray, jbyteArray, jbyteArray, jint, jbyteArray, jint, jbyteArray, jintArray, jboolean);
static jbyte *bytes(JNIEnv *e, jbyteArray a, jboolean *c) { return (jbyte *)a; }
static void rbytes(JNIEnv *e, jbyteArray a, jbyte *b, jint m) { }
static jint *ints(JNIEnv *e, jintArray a, jboolean *c) { return (jint *)a; }
static void rints(JNIEnv *e, jintArray a, jint *b, jint m) { }
static jclass find(JNIEnv *e, const char *n) { fprintf(stderr, "a Java exception: %s\n", n); exit(3); }
int main(int argc, char **argv) {
  struct JNINativeInterface_ f; memset(&f, 0, sizeof f); f.GetByteArrayElements = bytes; f.ReleaseByteArrayElements = rbytes; f.GetIntArrayElements = ints; f.ReleaseIntArrayElements = rints; f.FindClass = find;
  JNIEnv env = &f; char block[1000]; int n = 0, count = 0;
  for (int i = 4; i < argc; i++, count++) { strcpy(block + n, argv[i]); n += strlen(argv[i]) + 1; }
  Java_java_lang_ProcessImpl_init(&env, 0);
  for (int round = 0; round < 3; round++) {
    jint fds[3] = {-1, -1, -1}; struct timespec a, b; clock_gettime(CLOCK_MONOTONIC, &a);
    int pid = Java_java_lang_ProcessImpl_forkAndExec(&env, 0, 1, (jbyteArray)argv[1], (jbyteArray)argv[3], (jbyteArray)block, count, (jbyteArray)"A=b\0", 1, (jbyteArray)argv[2], (jintArray)fds, 0);
    clock_gettime(CLOCK_MONOTONIC, &b);
    char out[1000]; int got; write(fds[0], "in\n", 3); close(fds[0]); printf("started %d\n", pid > 0);
    while ((got = read(fds[1], out, sizeof out)) > 0) fwrite(out, 1, got, stdout);
    int st; waitpid(pid, &st, 0); printf("exit %d\n", WEXITSTATUS(st));
    fprintf(stderr, "%ld ms\n", (b.tv_sec - a.tv_sec) * 1000 + (b.tv_nsec - a.tv_nsec) / 1000000);
  }
}
