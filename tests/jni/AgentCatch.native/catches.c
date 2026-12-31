#include <jvmti.h>
#include <stdio.h>
#include <string.h>
static jvmtiEnv *ti;
static void place(jvmtiEnv *t, const char *what, jthread th, jmethodID m, jlocation at) {
    char *name = 0; jmethodID top = 0; jlocation stands = -1;
    (*t)->GetMethodName(t, m, &name, 0, 0);
    jvmtiError e = (*t)->GetFrameLocation(t, th, 0, &top, &stands);
    printf("%s in %s at %d: error %d, %s method, stands at %d\n", what, name, (int) at, e, top == m ? "the same" : "another", (int) stands);
    fflush(stdout);
    (*t)->Deallocate(t, (unsigned char *) name);
}
static void JNICALL thrown(jvmtiEnv *t, JNIEnv *env, jthread th, jmethodID m, jlocation at, jobject e, jmethodID cm, jlocation caught) { place(t, "thrown", th, m, at); }
static void JNICALL caught(jvmtiEnv *t, JNIEnv *env, jthread th, jmethodID m, jlocation at, jobject e) { place(t, "caught", th, m, at); }
JNIEXPORT jint JNICALL Agent_OnLoad(JavaVM *vm, char *options, void *r) {
    if ((*vm)->GetEnv(vm, (void **) &ti, JVMTI_VERSION_1_2) != JNI_OK) return JNI_ERR;
    jvmtiCapabilities c; memset(&c, 0, sizeof c); c.can_generate_exception_events = 1;
    if ((*ti)->AddCapabilities(ti, &c) != 0) return JNI_ERR;
    jvmtiEventCallbacks cb; memset(&cb, 0, sizeof cb); cb.Exception = thrown; cb.ExceptionCatch = caught;
    return (*ti)->SetEventCallbacks(ti, &cb, sizeof cb) == 0 ? JNI_OK : JNI_ERR;
}
JNIEXPORT void JNICALL Java_AgentCatch_tell(JNIEnv *env, jclass k, jboolean on) {
    jthread self; (*ti)->GetCurrentThread(ti, &self);
    (*ti)->SetEventNotificationMode(ti, on ? JVMTI_ENABLE : JVMTI_DISABLE, JVMTI_EVENT_EXCEPTION, self);
    (*ti)->SetEventNotificationMode(ti, on ? JVMTI_ENABLE : JVMTI_DISABLE, JVMTI_EVENT_EXCEPTION_CATCH, self);
}
